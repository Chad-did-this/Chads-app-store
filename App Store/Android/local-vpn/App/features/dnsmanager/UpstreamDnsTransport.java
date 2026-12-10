package com.chads.localvpn.dns;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.Closeable;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.Socket;
import java.util.Arrays;

public final class UpstreamDnsTransport implements Closeable {
    private final InetSocketAddress upstreamResolverEndpoint;
    private final SocketProtection socketProtection;
    private final int queryTimeoutMilliseconds;
    private final SessionResourceRegistry activeDnsQueryResources = new SessionResourceRegistry();

    public UpstreamDnsTransport(String resolverAddress, SocketProtection socketProtection) throws IOException {
        this(new InetSocketAddress(DnsResolverAddressParser.parse(resolverAddress), 53), socketProtection, NetworkLimits.DNS_QUERY_TIMEOUT_MS);
    }

    public UpstreamDnsTransport(InetSocketAddress upstreamResolverEndpoint, SocketProtection socketProtection, int queryTimeoutMilliseconds) {
        if (upstreamResolverEndpoint.isUnresolved() || upstreamResolverEndpoint.getPort() == 0 || queryTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Resolved DNS endpoint and positive deadline required");
        }
        this.upstreamResolverEndpoint = upstreamResolverEndpoint;
        this.socketProtection = socketProtection;
        this.queryTimeoutMilliseconds = queryTimeoutMilliseconds;
    }

    public byte[] resolve(byte[] dnsQueryBytes) throws IOException {
        if (DnsQueryMessage.parseDnsQuery(dnsQueryBytes) == null) {
            throw new IOException("Invalid DNS query");
        }
        try (SessionResourceRegistry.Lease<SessionResourceRegistry> registeredQueryResources = activeDnsQueryResources.registerOwnedSessionResource(new SessionResourceRegistry());
             DnsQueryDeadline queryDeadline = new DnsQueryDeadline(queryTimeoutMilliseconds, registeredQueryResources.get())) {
            if (dnsQueryBytes.length > 65507) {
                return resolveDnsOverTcp(dnsQueryBytes, registeredQueryResources.get(), queryDeadline);
            }
            try (SessionResourceRegistry.Lease<DatagramSocket> registeredSocket = registeredQueryResources.get().registerOwnedSessionResource(new DatagramSocket(null))) {
                DatagramSocket resolverSocket = registeredSocket.get();
                if (!socketProtection.protect(resolverSocket)) {
                    throw new IOException("Could not protect DNS socket");
                }
                resolverSocket.connect(upstreamResolverEndpoint);

                resolverSocket.setSoTimeout(queryDeadline.remainingMillis());
                resolverSocket.send(new DatagramPacket(dnsQueryBytes, dnsQueryBytes.length));

                byte[] responseBuffer = new byte[65535];
                DatagramPacket responseDatagram = new DatagramPacket(responseBuffer, responseBuffer.length);
                resolverSocket.receive(responseDatagram);
                byte[] dnsResponseBytes = Arrays.copyOf(responseBuffer, responseDatagram.getLength());

                DnsResponseValidator.validateResponseQuestion(dnsQueryBytes, dnsResponseBytes);
                if ((dnsResponseBytes[2] & 2) != 0) {
                    return resolveDnsOverTcp(dnsQueryBytes, registeredQueryResources.get(), queryDeadline);
                }
                DnsResponseValidator.validateCompleteResponse(dnsQueryBytes, dnsResponseBytes);
                queryDeadline.remainingMillis();
                return dnsResponseBytes;
            } catch (IOException transportFailure) {
                if (queryDeadline.expired()) {
                    throw new SocketTimeoutException("DNS query deadline expired");
                }
                throw transportFailure;
            }
        }
    }

    private byte[] resolveDnsOverTcp(byte[] dnsQueryBytes, SessionResourceRegistry queryResourceRegistry, DnsQueryDeadline queryDeadline) throws IOException {
        try (SessionResourceRegistry.Lease<Socket> registeredSocket = queryResourceRegistry.registerOwnedSessionResource(new Socket())) {
            Socket resolverSocket = registeredSocket.get();
            if (!socketProtection.protect(resolverSocket)) {
                throw new IOException("Could not protect DNS TCP socket");
            }
            resolverSocket.connect(upstreamResolverEndpoint, queryDeadline.remainingMillis());

            DataOutputStream resolverOutputStream = new DataOutputStream(resolverSocket.getOutputStream());
            resolverOutputStream.writeShort(dnsQueryBytes.length);
            resolverOutputStream.write(dnsQueryBytes);
            resolverOutputStream.flush();

            byte[] responseLengthPrefix = readExactNumberOfBytes(resolverSocket, 2, queryDeadline);
            int responseLength = DnsQueryMessage.readUnsigned16BitValue(responseLengthPrefix, 0);
            if (responseLength < 17) {
                throw new IOException("Invalid DNS TCP response size");
            }
            byte[] dnsResponseBytes = readExactNumberOfBytes(resolverSocket, responseLength, queryDeadline);
            DnsResponseValidator.validateCompleteResponse(dnsQueryBytes, dnsResponseBytes);
            queryDeadline.remainingMillis();
            return dnsResponseBytes;
        }
    }

    private static byte[] readExactNumberOfBytes(Socket resolverSocket, int responseLength, DnsQueryDeadline queryDeadline) throws IOException {
        byte[] receivedBytes = new byte[responseLength];
        InputStream resolverInputStream = resolverSocket.getInputStream();
        int numberOfBytesReceived = 0;
        while (numberOfBytesReceived < responseLength) {
            resolverSocket.setSoTimeout(queryDeadline.remainingMillis());
            int numberOfBytesRead = resolverInputStream.read(receivedBytes, numberOfBytesReceived, responseLength - numberOfBytesReceived);
            if (numberOfBytesRead < 0) {
                throw new IOException("DNS TCP response ended early");
            }
            numberOfBytesReceived += numberOfBytesRead;
        }
        return receivedBytes;
    }

    public void close() throws IOException {

        activeDnsQueryResources.close();
    }
}
