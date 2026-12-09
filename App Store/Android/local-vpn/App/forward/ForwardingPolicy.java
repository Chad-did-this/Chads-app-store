package com.chads.localvpn.forward;

import com.chads.localvpn.dns.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;

public final class ForwardingPolicy {
    private final DomainRules domains;
    private final DestinationRules destinations;
    private final InetAddress resolver;
    private final SocketProtection protection;
    public interface Events { void event(String kind, String detail); }
    private final NetworkDiagnostics diagnostics;

    public ForwardingPolicy(String domains, String destinations, String resolver, SocketProtection protection, Events events) throws IOException {
        this.domains = new DomainRules(domains);
        this.destinations = new DestinationRules(destinations);
        if (!resolver.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) throw new IOException("Resolver must be IPv4");
        for (String part : resolver.split("\\.")) if (Integer.parseInt(part)>255) throw new IOException("Invalid resolver");
        this.resolver = InetAddress.getByName(resolver);
        this.protection = protection;
        this.diagnostics = new NetworkDiagnostics(events);
    }

    public boolean allows(SocksAddress target) {
        if (target.port == 0 || destinations.blocks(target.address, target.port)) {
            diagnostics.event("BLOCK", target.toString());
            return false;
        }
        return true;
    }

    public byte[] dns(byte[] request) throws IOException {
        DnsMessage question = DnsMessage.parse(request);
        if (question == null) throw new IOException("Invalid DNS query");
        if (domains.blocks(question.name)) {
            diagnostics.event("DNS BLOCK", question.name);
            return question.failure(request,3);
        }
        try (DatagramSocket socket = new DatagramSocket(null)) {
            if (!protection.protect(socket)) throw new IOException("VPN bypass failed");
            socket.connect(resolver,53);
            socket.setSoTimeout(2500);
            socket.send(new DatagramPacket(request,request.length));
            byte[] buffer = new byte[4096];
            DatagramPacket reply = new DatagramPacket(buffer,buffer.length);
            socket.receive(reply);
            if (reply.getLength()<12 || buffer[0]!=request[0] || buffer[1]!=request[1] || (buffer[2]&128)==0) throw new IOException("Invalid DNS reply");
            diagnostics.event("DNS ALLOW",question.name);
            return Arrays.copyOf(buffer,reply.getLength());
        } catch (IOException e) {
            diagnostics.event("DNS ERROR",question.name);
            return question.failure(request,2);
        }
    }

    public void event(String kind, String detail) { diagnostics.event(kind,detail); }

    public void failure(FailureReason reason) { diagnostics.failure(reason); }
}
