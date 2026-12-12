package com.chads.localvpn.dns;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.data.DnsTrafficObserver;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.Socket;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class UpstreamDnsTransport implements AsyncResourceCleanup {

    private static final int DNS_RESOLVER_PORT = 53;
    private static final int MAXIMUM_UDP_PAYLOAD_BYTES = 65507;
    private static final int MAXIMUM_DNS_MESSAGE_BYTES = 65535;
    private static final int MINIMUM_DNS_MESSAGE_BYTES = 17;
    private static final int TCP_MESSAGE_LENGTH_PREFIX_BYTES = 2;
    private static final int DNS_FLAGS_BYTE_OFFSET = 2;
    private static final int DNS_TRUNCATED_RESPONSE_FLAG = 2;

    private final InetSocketAddress upstreamResolverEndpoint;
    private final SocketProtection socketProtection;
    private final int queryTimeoutMilliseconds;
    private final DnsTrafficObserver trafficObserver;
    private final AtomicLong upstreamQueryPayloadBytes = new AtomicLong();
    private final AtomicLong upstreamResponsePayloadBytes = new AtomicLong();
    private final SessionResourceRegistry activeDnsQueryResources = new SessionResourceRegistry();

    public UpstreamDnsTransport(String resolverAddress, SocketProtection socketProtection) throws IOException {

        this(resolverAddress, socketProtection, new DnsTrafficObserver() {});
    }

    public UpstreamDnsTransport(String resolverAddress, SocketProtection socketProtection, DnsTrafficObserver observer) throws IOException {

        this(new InetSocketAddress(DnsResolverAddressParser.parseNumericDnsResolverAddress(resolverAddress), DNS_RESOLVER_PORT),
            socketProtection, NetworkLimits.DNS_QUERY_TIMEOUT_MS, observer);
    }

    public UpstreamDnsTransport(InetSocketAddress upstreamResolverEndpoint, SocketProtection socketProtection, int queryTimeoutMilliseconds) {

        this(upstreamResolverEndpoint, socketProtection, queryTimeoutMilliseconds, new DnsTrafficObserver() {});
    }

    public UpstreamDnsTransport(InetSocketAddress upstreamResolverEndpoint, SocketProtection socketProtection,
            int queryTimeoutMilliseconds, DnsTrafficObserver observer) {

        if (upstreamResolverEndpoint.isUnresolved() || upstreamResolverEndpoint.getPort() == 0 || queryTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Resolved DNS endpoint and positive deadline required");
        }
        this.upstreamResolverEndpoint = upstreamResolverEndpoint;
        this.socketProtection = socketProtection;
        this.queryTimeoutMilliseconds = queryTimeoutMilliseconds;
        trafficObserver = observer;
    }

    public byte[] resolveQueryUsingUpstreamDnsServer(byte[] dnsQueryBytes) throws IOException {

        return resolveQueryUsingUpstreamDnsServer(dnsQueryBytes, queryTimeoutMilliseconds);
    }

    public byte[] resolveQueryUsingUpstreamDnsServer(byte[] dnsQueryBytes, int remainingBudgetMilliseconds) throws IOException {

        if (remainingBudgetMilliseconds <= 0) {
            throw new SocketTimeoutException("DNS arrival deadline expired");
        }

        if (DnsQueryMessage.parseDnsQuery(dnsQueryBytes) == null) {
            throw new IOException("Invalid DNS query");
        }
        try (SessionResourceRegistry.OwnedResourceLease<SessionResourceRegistry> registeredQueryResources =
                 activeDnsQueryResources.acquireOwnedSessionResource(SessionResourceRegistry::new);
             DnsQueryDeadline queryDeadline = new DnsQueryDeadline(Math.min(queryTimeoutMilliseconds, remainingBudgetMilliseconds), registeredQueryResources.getOwnedResource())) {
            if (dnsQueryBytes.length > MAXIMUM_UDP_PAYLOAD_BYTES) {

                return resolveDnsOverTcp(dnsQueryBytes, registeredQueryResources.getOwnedResource(), queryDeadline);
            }

            return resolveDnsOverUdpWithTcpFallback(dnsQueryBytes, registeredQueryResources.getOwnedResource(), queryDeadline);
        }
    }

    private byte[] resolveDnsOverUdpWithTcpFallback(byte[] dnsQueryBytes,
            SessionResourceRegistry queryResourceRegistry, DnsQueryDeadline queryDeadline) throws IOException {

        try (SessionResourceRegistry.OwnedResourceLease<DatagramSocket> registeredSocket =
                queryResourceRegistry.acquireOwnedSessionResource(() -> new DatagramSocket(null))) {

            DatagramSocket resolverSocket = registeredSocket.getOwnedResource();

            connectProtectedUdpResolverSocket(resolverSocket);

            sendUdpDnsQuery(resolverSocket, dnsQueryBytes, queryDeadline);

            byte[] dnsResponseBytes = receiveUdpDnsResponse(resolverSocket);

            DnsResponseValidator.validateResponseQuestion(dnsQueryBytes, dnsResponseBytes);

            if (isTruncatedDnsResponse(dnsResponseBytes)) {
                return resolveDnsOverTcp(dnsQueryBytes, queryResourceRegistry, queryDeadline);
            }

            DnsResponseValidator.validateCompleteResponse(dnsQueryBytes, dnsResponseBytes);

            queryDeadline.getRemainingQueryTimeMilliseconds();

            return dnsResponseBytes;

        } catch (IOException transportFailure) {

            if (queryDeadline.hasQueryDeadlineExpired()) {
                throw new SocketTimeoutException("DNS query deadline expired");
            }

            throw transportFailure;
        }
    }

    private void connectProtectedUdpResolverSocket(DatagramSocket resolverSocket) throws IOException {

        if (!socketProtection.protectSocketFromVpnRouting(resolverSocket)) {
            throw new IOException("Could not protect DNS socket");
        }

        resolverSocket.connect(upstreamResolverEndpoint);
    }

    private byte[] resolveDnsOverTcp(byte[] dnsQueryBytes, SessionResourceRegistry queryResourceRegistry,
        DnsQueryDeadline queryDeadline) throws IOException {

        try (SessionResourceRegistry.OwnedResourceLease<Socket> registeredSocket = queryResourceRegistry.acquireOwnedSessionResource(Socket::new)) {
            Socket resolverSocket = registeredSocket.getOwnedResource();
            if (!socketProtection.protectSocketFromVpnRouting(resolverSocket)) {
                throw new IOException("Could not protect DNS TCP socket");
            }
            resolverSocket.connect(upstreamResolverEndpoint, queryDeadline.getRemainingQueryTimeMilliseconds());

            sendTcpDnsQuery(resolverSocket, dnsQueryBytes);

            byte[] dnsResponseBytes = readTcpDnsResponse(resolverSocket, queryDeadline);

            DnsResponseValidator.validateCompleteResponse(dnsQueryBytes, dnsResponseBytes);
            queryDeadline.getRemainingQueryTimeMilliseconds();
            return dnsResponseBytes;
        }
    }

    private byte[] readTcpDnsResponse(Socket resolverSocket, DnsQueryDeadline queryDeadline) throws IOException {

        byte[] responseLengthPrefix = readExactNumberOfBytes(
            resolverSocket, TCP_MESSAGE_LENGTH_PREFIX_BYTES, queryDeadline, false);

        int responseLength = DnsQueryMessage.readUnsigned16BitValue(responseLengthPrefix, 0);

        if (responseLength < MINIMUM_DNS_MESSAGE_BYTES) {
            throw new IOException("Invalid DNS TCP response size");
        }

        return readExactNumberOfBytes(resolverSocket, responseLength, queryDeadline, true);
    }

    private byte[] readExactNumberOfBytes(Socket resolverSocket, int responseLength, DnsQueryDeadline queryDeadline, boolean countPayloadBytes) throws IOException {

        byte[] receivedBytes = new byte[responseLength];
        InputStream resolverInputStream = resolverSocket.getInputStream();
        int numberOfBytesReceived = 0;
        while (numberOfBytesReceived < responseLength) {
            resolverSocket.setSoTimeout(queryDeadline.getRemainingQueryTimeMilliseconds());
            int numberOfBytesRead = resolverInputStream.read(receivedBytes, numberOfBytesReceived, responseLength - numberOfBytesReceived);
            if (numberOfBytesRead < 0) {
                throw new IOException("DNS TCP response ended early");
            }
            numberOfBytesReceived += numberOfBytesRead;

            if (countPayloadBytes) {
                recordDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_RESPONSE, numberOfBytesRead);
            }
        }
        return receivedBytes;
    }

    public CompletableFuture<Void> requestResourceCleanup() {

        return activeDnsQueryResources.requestResourceCleanup();
    }

    public void close() throws IOException {

        activeDnsQueryResources.close();
    }

    private void sendUdpDnsQuery(DatagramSocket resolverSocket, byte[] dnsQueryBytes,
            DnsQueryDeadline queryDeadline) throws IOException {

        resolverSocket.setSoTimeout(queryDeadline.getRemainingQueryTimeMilliseconds());

        resolverSocket.send(new DatagramPacket(dnsQueryBytes, dnsQueryBytes.length));
        recordDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY, dnsQueryBytes.length);
    }

    private byte[] receiveUdpDnsResponse(DatagramSocket resolverSocket) throws IOException {

        byte[] responseBuffer = new byte[MAXIMUM_DNS_MESSAGE_BYTES];

        DatagramPacket responseDatagram = new DatagramPacket(responseBuffer, responseBuffer.length);

        resolverSocket.receive(responseDatagram);
        recordDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_RESPONSE, responseDatagram.getLength());

        return Arrays.copyOf(responseBuffer, responseDatagram.getLength());
    }

    private void recordDnsPayloadBytes(DnsPayloadDirection direction, int bytes) {

        if (direction == DnsPayloadDirection.UPSTREAM_QUERY) {
            upstreamQueryPayloadBytes.addAndGet(bytes);
        } else if (direction == DnsPayloadDirection.UPSTREAM_RESPONSE) {
            upstreamResponsePayloadBytes.addAndGet(bytes);
        }

        try {
            trafficObserver.recordDnsPayloadBytes(direction, bytes);
        } catch (RuntimeException failedStatisticsObserver) {
        }
    }

    public InetSocketAddress getUpstreamResolverEndpoint() {

        return upstreamResolverEndpoint;
    }

    public long getUpstreamQueryPayloadBytes() {

        return upstreamQueryPayloadBytes.get();
    }

    public long getUpstreamResponsePayloadBytes() {

        return upstreamResponsePayloadBytes.get();
    }

    private boolean isTruncatedDnsResponse(byte[] dnsResponseBytes) {

        return (dnsResponseBytes[DNS_FLAGS_BYTE_OFFSET] & DNS_TRUNCATED_RESPONSE_FLAG) != 0;
    }

    private void sendTcpDnsQuery(Socket resolverSocket, byte[] dnsQueryBytes) throws IOException {

        DataOutputStream resolverOutputStream = new DataOutputStream(resolverSocket.getOutputStream());

        resolverOutputStream.writeShort(dnsQueryBytes.length);

        resolverOutputStream.write(dnsQueryBytes);

        resolverOutputStream.flush();
        recordDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY, dnsQueryBytes.length);
    }
}
