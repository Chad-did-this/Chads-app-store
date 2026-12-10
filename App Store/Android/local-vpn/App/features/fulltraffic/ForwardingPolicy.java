package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.DnsTransport;
import com.chads.localvpn.dns.DomainRules;
import java.io.Closeable;
import java.io.IOException;

public final class ForwardingPolicy implements Closeable {
    private final DestinationRules destinations;
    private final DnsForwardingPolicy dns;
    public interface Events {
        void event(String kind, String detail);
    }
    private final NetworkDiagnostics diagnostics;

    public ForwardingPolicy(String domains, String destinations, String resolver,
            SocketProtection protection, Events events) throws IOException {
        this(domains, destinations, new DnsTransport(resolver, protection), events);
    }

    public ForwardingPolicy(String domains, String destinations, DnsTransport resolver, Events events) {
        DomainRules domainRules = new DomainRules(domains);
        this.destinations = new DestinationRules(destinations);
        diagnostics = new NetworkDiagnostics(events);
        dns = new DnsForwardingPolicy(domainRules, resolver, diagnostics);
    }

    public boolean allows(SocksAddress target) {
        if (target.port == 0 || destinations.blocks(target.address, target.port)) {
            diagnostics.event("BLOCK", target.toString());
            return false;
        }
        return true;
    }

    public byte[] dns(byte[] request) throws IOException {
        return dns.resolve(request);
    }

    public void event(String kind, String detail) {
        diagnostics.event(kind, detail);
    }

    public void failure(FailureReason reason) {
        diagnostics.failure(reason);
    }

    @Override
    public void close() throws IOException {
        dns.close();
    }
}
