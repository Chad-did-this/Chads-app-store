package com.chads.localvpn.dns;

import android.net.VpnService;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.io.IOException;
import java.util.Arrays;

public final class DnsResolver {
    private final VpnService service;
    private final InetAddress upstream;
    public DnsResolver(VpnService service, String address) throws IOException {
        this.service = service;
        if (!address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) throw new IOException("Resolver must be an IPv4 address");
        String[] parts = address.split("\\."); byte[] raw = new byte[4];
        for (int i=0;i<4;i++) { int n = Integer.parseInt(parts[i]); if(n>255) throw new IOException("Invalid resolver IP"); raw[i]=(byte)n; }
        upstream = InetAddress.getByAddress(raw);
    }
    public byte[] resolve(byte[] query) throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            if (!service.protect(socket)) throw new IOException("Could not protect DNS socket");
            socket.connect(upstream,53); socket.setSoTimeout(2500);
            socket.send(new DatagramPacket(query,query.length));
            byte[] buffer = new byte[4096]; DatagramPacket response = new DatagramPacket(buffer,buffer.length);
            socket.receive(response);
            if(response.getLength()<12 || buffer[0]!=query[0] || buffer[1]!=query[1] || (buffer[2]&128)==0) throw new IOException("Invalid DNS reply");
            return Arrays.copyOf(buffer,response.getLength());
        }
    }
}
