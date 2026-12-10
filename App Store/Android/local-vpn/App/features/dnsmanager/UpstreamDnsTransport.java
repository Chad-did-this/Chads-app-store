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
    private final InetSocketAddress upstream;
    private final SocketProtection protection;
    private final int budgetMillis;
    private final SessionResourceRegistry sessions = new SessionResourceRegistry();

    public UpstreamDnsTransport(String address, SocketProtection protection) throws IOException {
        this(new InetSocketAddress(DnsResolverAddressParser.parse(address), 53), protection, NetworkLimits.DNS_QUERY_TIMEOUT_MS);
    }

    public UpstreamDnsTransport(InetSocketAddress upstream, SocketProtection protection, int budgetMillis) {
        if (upstream.isUnresolved() || upstream.getPort() == 0 || budgetMillis <= 0) {
            throw new IllegalArgumentException("Resolved DNS endpoint and positive deadline required");
        }
        this.upstream = upstream;
        this.protection = protection;
        this.budgetMillis = budgetMillis;
    }

    public byte[] resolve(byte[] query) throws IOException {
        if (DnsQueryMessage.parse(query) == null) throw new IOException("Invalid DNS query");
        try (SessionResourceRegistry.Lease<SessionResourceRegistry> session = sessions.track(new SessionResourceRegistry());
             DnsQueryDeadline deadline = new DnsQueryDeadline(budgetMillis, session.get())) {
            if (query.length > 65507) return tcp(query, session.get(), deadline);
            try (SessionResourceRegistry.Lease<DatagramSocket> owned = session.get().track(new DatagramSocket(null))) {
                DatagramSocket socket = owned.get();
                if (!protection.protect(socket)) throw new IOException("Could not protect DNS socket");
                socket.connect(upstream);
                socket.setSoTimeout(deadline.remainingMillis());
                socket.send(new DatagramPacket(query, query.length));
                byte[] buffer = new byte[65535];
                DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                socket.receive(response);
                byte[] reply = Arrays.copyOf(buffer, response.getLength());
                DnsResponseValidator.question(query, reply);
                if ((reply[2] & 2) != 0) return tcp(query, session.get(), deadline);
                DnsResponseValidator.complete(query, reply);
                deadline.remainingMillis();
                return reply;
            } catch (IOException error) {
                if (deadline.expired()) throw new SocketTimeoutException("DNS query deadline expired");
                throw error;
            }
        }
    }

    private byte[] tcp(byte[] query, SessionResourceRegistry resources, DnsQueryDeadline deadline) throws IOException {
        try (SessionResourceRegistry.Lease<Socket> owned = resources.track(new Socket())) {
            Socket socket = owned.get();
            if (!protection.protect(socket)) throw new IOException("Could not protect DNS TCP socket");
            socket.connect(upstream, deadline.remainingMillis());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            output.writeShort(query.length);
            output.write(query);
            output.flush();
            byte[] prefix = read(socket, 2, deadline);
            int size = DnsQueryMessage.u16(prefix, 0);
            if (size < 17) throw new IOException("Invalid DNS TCP response size");
            byte[] response = read(socket, size, deadline);
            DnsResponseValidator.complete(query, response);
            deadline.remainingMillis();
            return response;
        }
    }

    private static byte[] read(Socket socket, int size, DnsQueryDeadline deadline) throws IOException {
        byte[] result = new byte[size];
        InputStream input = socket.getInputStream();
        int cursor = 0;
        while (cursor < size) {
            socket.setSoTimeout(deadline.remainingMillis());
            int count = input.read(result, cursor, size - cursor);
            if (count < 0) throw new IOException("DNS TCP response ended early");
            cursor += count;
        }
        return result;
    }

    public void close() throws IOException { sessions.close(); }
}
