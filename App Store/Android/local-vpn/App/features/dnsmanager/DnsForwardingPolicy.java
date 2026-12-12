package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.DnsRequestScheduler;
import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.core.resources.ResourceReleaseOperation;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import java.io.IOException;

final class DnsForwardingPolicy implements AsyncResourceCleanup {

    private static final int DNS_NAME_ERROR_RESPONSE_CODE = 3;
    private static final int DNS_SERVER_FAILURE_RESPONSE_CODE = 2;
    private static final int DNS_REFUSED_RESPONSE_CODE = 5;

    private final DomainBlockingRules domainBlockingRules;
    private final UpstreamDnsTransport upstreamDnsResolver;
    private final NetworkDiagnostics networkDiagnostics;
    private final DnsRequestScheduler dnsRequestScheduler;
    private final BooleanSupplier isEffectiveResolverAllowed;

    DnsForwardingPolicy(DomainBlockingRules domainBlockingRules, UpstreamDnsTransport upstreamDnsResolver,
            NetworkDiagnostics networkDiagnostics, BooleanSupplier isEffectiveResolverAllowed) throws IOException {

        this.domainBlockingRules = domainBlockingRules;
        this.upstreamDnsResolver = upstreamDnsResolver;
        this.networkDiagnostics = networkDiagnostics;
        this.isEffectiveResolverAllowed = isEffectiveResolverAllowed;
        dnsRequestScheduler = new DnsRequestScheduler();
    }

    byte[] resolveQueryWithDomainBlockingRules(byte[] dnsQueryBytes) throws IOException {

        return resolveQueryWithDomainBlockingRules(dnsQueryBytes, NetworkLimits.DNS_QUERY_TIMEOUT_MS);
    }

    private byte[] resolveQueryWithDomainBlockingRules(byte[] dnsQueryBytes, int remainingBudgetMilliseconds) throws IOException {

        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(dnsQueryBytes);

        if (parsedDnsQuery == null) {
            throw new IOException("Invalid DNS query");
        }

        if (domainBlockingRules.isDomainBlocked(parsedDnsQuery.requestedDomainName)) {
            networkDiagnostics.recordNetworkEvent("DNS BLOCK", parsedDnsQuery.requestedDomainName);
            networkDiagnostics.recordNetworkOutcome(NetworkOutcome.DNS_QUERY_BLOCKED);
            return createLocalDnsReply(parsedDnsQuery, dnsQueryBytes, DNS_NAME_ERROR_RESPONSE_CODE);
        }

        return resolveAllowedDnsQuery(dnsQueryBytes, parsedDnsQuery, remainingBudgetMilliseconds);
    }

    private byte[] resolveAllowedDnsQuery(byte[] dnsQueryBytes, DnsQueryMessage parsedDnsQuery, int remainingBudgetMilliseconds) {

        if (!isEffectiveResolverAllowed.getAsBoolean()) {
            networkDiagnostics.recordNetworkOutcome(NetworkOutcome.DNS_UPSTREAM_BLOCKED);
            networkDiagnostics.recordNetworkEvent("DNS REFUSED", parsedDnsQuery.requestedDomainName);
            return createLocalDnsReply(parsedDnsQuery, dnsQueryBytes, DNS_REFUSED_RESPONSE_CODE);
        }

        try {

            byte[] dnsResponseBytes = upstreamDnsResolver.resolveQueryUsingUpstreamDnsServer(dnsQueryBytes, remainingBudgetMilliseconds);
            networkDiagnostics.recordNetworkOutcome(NetworkOutcome.DNS_QUERY_ALLOWED);
            networkDiagnostics.recordNetworkEvent("DNS ALLOW", parsedDnsQuery.requestedDomainName);
            return dnsResponseBytes;
        } catch (IOException dnsResolutionFailure) {
            networkDiagnostics.recordNetworkOutcome(NetworkOutcome.DNS_QUERY_FAILED);
            networkDiagnostics.recordNetworkEvent("DNS ERROR", parsedDnsQuery.requestedDomainName);
            return createLocalDnsReply(parsedDnsQuery, dnsQueryBytes, DNS_SERVER_FAILURE_RESPONSE_CODE);
        }
    }

    private byte[] createLocalDnsReply(DnsQueryMessage query, byte[] queryBytes, int responseCode) {

        byte[] response = query.createDnsFailureResponse(queryBytes, responseCode);
        networkDiagnostics.recordGeneratedDnsReplyBytes(response.length);
        return response;
    }

    void submitDnsQuery(byte[] dnsQueryBytes, Consumer<byte[]> returnDnsResponse) {

        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(dnsQueryBytes);

        if (parsedDnsQuery == null) {
            networkDiagnostics.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);
            return;
        }

        dnsRequestScheduler.submitDnsRequest(remainingBudget -> {
            try {
                returnDnsResponse.accept(resolveQueryWithDomainBlockingRules(dnsQueryBytes, remainingBudget));
            } catch (IOException invalidQuery) {
                networkDiagnostics.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);
            }
        }, () -> {
            networkDiagnostics.recordNetworkOutcome(NetworkOutcome.DNS_QUERY_FAILED);
            networkDiagnostics.recordNetworkEvent("DNS ERROR", "DNS arrival deadline or capacity exceeded");
            returnDnsResponse.accept(createLocalDnsReply(parsedDnsQuery, dnsQueryBytes, DNS_SERVER_FAILURE_RESPONSE_CODE));
        });
    }

    public long getUpstreamQueryPayloadBytes() {

        return upstreamDnsResolver.getUpstreamQueryPayloadBytes();
    }

    public long getUpstreamResponsePayloadBytes() {

        return upstreamDnsResolver.getUpstreamResponsePayloadBytes();
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        return ResourceReleaseOperation.combineReleaseResults(Arrays.asList(
            upstreamDnsResolver.requestResourceCleanup(), dnsRequestScheduler.requestResourceCleanup()));
    }

    public void close() throws IOException {

        ResourceReleaseOperation.awaitReleaseCompletion(requestResourceCleanup(), NetworkLimits.WORKER_STOP_TIMEOUT_MS);
    }
}
