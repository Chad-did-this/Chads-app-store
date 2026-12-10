package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import java.io.Closeable;
import java.io.IOException;

final class DnsForwardingPolicy implements Closeable {

    private final DomainBlockingRules domainBlockingRules;
    private final UpstreamDnsTransport upstreamDnsResolver;
    private final NetworkDiagnostics networkDiagnostics;

    DnsForwardingPolicy(DomainBlockingRules domainBlockingRules, UpstreamDnsTransport upstreamDnsResolver, NetworkDiagnostics networkDiagnostics) {
        this.domainBlockingRules = domainBlockingRules;
        this.upstreamDnsResolver = upstreamDnsResolver;
        this.networkDiagnostics = networkDiagnostics;
    }

    byte[] resolveQueryWithDomainBlockingRules(byte[] dnsQueryBytes) throws IOException {
        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(dnsQueryBytes);

        if (parsedDnsQuery == null) {
            throw new IOException("Invalid DNS query");
        }

        if (domainBlockingRules.isDomainBlocked(parsedDnsQuery.requestedDomainName)) {
            networkDiagnostics.recordNetworkEvent("DNS BLOCK", parsedDnsQuery.requestedDomainName);
            return parsedDnsQuery.createDnsFailureResponse(dnsQueryBytes, 3);
        }

        try {
            byte[] dnsResponseBytes = upstreamDnsResolver.resolveQueryUsingUpstreamDnsServer(dnsQueryBytes);
            networkDiagnostics.recordNetworkEvent("DNS ALLOW", parsedDnsQuery.requestedDomainName);
            return dnsResponseBytes;
        } catch (IOException dnsResolutionFailure) {
            networkDiagnostics.recordNetworkEvent("DNS ERROR", parsedDnsQuery.requestedDomainName);
            return parsedDnsQuery.createDnsFailureResponse(dnsQueryBytes, 2);
        }
    }

    @Override
    public void close() throws IOException {
        upstreamDnsResolver.close();
    }
}
