package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import java.io.Closeable;
import java.io.IOException;

public final class TrafficForwardingPolicy implements Closeable {
    private final IpAndPortBlockingRules destinations;
    private final DnsForwardingPolicy dns;
    public interface Events {
        void event(String kind, String detail);
    }
    private final NetworkDiagnostics diagnostics;

    public TrafficForwardingPolicy(String domains, String destinations, String resolver,
            SocketProtection protection, Events events) throws IOException {
        this(domains, destinations, new UpstreamDnsTransport(resolver, protection), events);
    }

    public TrafficForwardingPolicy(String domains, String destinations, UpstreamDnsTransport resolver, Events events) {
        DomainBlockingRules domainRules = new DomainBlockingRules(domains);
        this.destinations = new IpAndPortBlockingRules(destinations);
        diagnostics = new NetworkDiagnostics(events);
        dns = new DnsForwardingPolicy(domainRules, resolver, diagnostics);
    }

    public boolean allows(SocksEndpointAddress target) {
        if (target.port == 0 || destinations.blocks(target.address, target.port)) {
            diagnostics.event("BLOCK", target.function toString() { [native code] }());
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

    public void failure(NetworkFailureReason reason) {
        diagnostics.failure(reason);
    }

    @Override
    public void close() throws IOException {
        dns.close();
    }
}
