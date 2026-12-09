package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.DnsMessage;
import com.chads.localvpn.dns.DnsTransport;
import com.chads.localvpn.dns.DomainRules;
import java.io.Closeable;
import java.io.IOException;

public final class ForwardingPolicy implements Closeable {
    private final DomainRules domains;
    private final DestinationRules destinations;
    private final DnsTransport resolver;
    public interface Events { void event(String kind, String detail); }
    private final NetworkDiagnostics diagnostics;

    public ForwardingPolicy(String domains, String destinations, String resolver,
            SocketProtection protection, Events events) throws IOException {
        this(domains, destinations, new DnsTransport(resolver, protection), events);
    }

    public ForwardingPolicy(String domains, String destinations, DnsTransport resolver, Events events) {
        this.domains = new DomainRules(domains);
        this.destinations = new DestinationRules(destinations);
        this.resolver = resolver;
        diagnostics = new NetworkDiagnostics(events);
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
            return question.failure(request, 3);
        }
        try {
            byte[] response = resolver.resolve(request);
            diagnostics.event("DNS ALLOW", question.name);
            return response;
        } catch (IOException error) {
            diagnostics.event("DNS ERROR", question.name);
            return question.failure(request, 2);
        }
    }

    public void event(String kind, String detail) { diagnostics.event(kind, detail); }
    public void failure(FailureReason reason) { diagnostics.failure(reason); }
    public void close() throws IOException { resolver.close(); }
}
