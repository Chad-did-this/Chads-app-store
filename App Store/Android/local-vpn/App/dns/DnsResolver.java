package com.chads.localvpn.dns;

import android.net.VpnService;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class DnsResolver implements AutoCloseable {
    private final VpnService service;
    private final InetAddress upstream;
    private final Set<DatagramSocket> sockets = new HashSet<>();
    private boolean closed;

    public DnsResolver(VpnService service, String address) throws IOException {
        this.service = service;
        if (!address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            throw new IOException("Resolver must be an IPv4 address");
        }
        String[] parts = address.split("\\.");
        byte[] raw = new byte[4];
        for (int index = 0; index < raw.length; index++) {
            int value = Integer.parseInt(parts[index]);
            if (value > 255) throw new IOException("Invalid resolver IP");
            raw[index] = (byte) value;
        }
        upstream = InetAddress.getByAddress(raw);
    }

    public byte[] resolve(byte[] query) throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            synchronized (sockets) {
                if (closed) throw new IOException("DNS session closed");
                sockets.add(socket);
            }
            try {
                if (!service.protect(socket)) throw new IOException("Could not protect DNS socket");
                socket.connect(upstream, 53);
                socket.setSoTimeout(2500);
                socket.send(new DatagramPacket(query, query.length));
                byte[] buffer = new byte[4096];
                DatagramPacket response = new DatagramPacket(buffer, buffer.length);
                socket.receive(response);
                if (response.getLength() < 12 || buffer[0] != query[0] || buffer[1] != query[1]
                        || (buffer[2] & 128) == 0) {
                    throw new IOException("Invalid DNS reply");
                }
                return Arrays.copyOf(buffer, response.getLength());
            } finally {
                synchronized (sockets) { sockets.remove(socket); }
            }
        }
    }

    public void close() {
        DatagramSocket[] active;
        synchronized (sockets) {
            closed = true;
            active = sockets.toArray(new DatagramSocket[0]);
            sockets.clear();
        }
        for (DatagramSocket socket : active) socket.close();
    }
}
