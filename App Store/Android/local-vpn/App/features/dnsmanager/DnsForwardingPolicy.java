package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import java.io.IOException;

final class DnsForwardingPolicy implements AsyncResourceCleanup {

    private static final int DNS_NAME_ERROR_RESPONSE_CODE = 3;
    private static final int DNS_SERVER_FAILURE_RESPONSE_CODE = 2;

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
            return parsedDnsQuery.createDnsFailureResponse(dnsQueryBytes, DNS_NAME_ERROR_RESPONSE_CODE);
        }

        return resolveAllowedDnsQuery(dnsQueryBytes, parsedDnsQuery);
    }

    private byte[] resolveAllowedDnsQuery(byte[] dnsQueryBytes, DnsQueryMessage parsedDnsQuery) {

        try {

            byte[] dnsResponseBytes = upstreamDnsResolver.resolveQueryUsingUpstreamDnsServer(dnsQueryBytes);
            networkDiagnostics.recordNetworkEvent("DNS ALLOW", parsedDnsQuery.requestedDomainName);
            return dnsResponseBytes;
        } catch (IOException dnsResolutionFailure) {
            networkDiagnostics.recordNetworkEvent("DNS ERROR", parsedDnsQuery.requestedDomainName);
            return parsedDnsQuery.createDnsFailureResponse(dnsQueryBytes, DNS_SERVER_FAILURE_RESPONSE_CODE);
        }
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        return upstreamDnsResolver.requestResourceCleanup();
    }

    public void close() throws IOException {

        upstreamDnsResolver.close();
    }
}
