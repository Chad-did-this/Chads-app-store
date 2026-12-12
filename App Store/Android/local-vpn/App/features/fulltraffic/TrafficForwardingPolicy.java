package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import java.io.IOException;

public final class TrafficForwardingPolicy implements AsyncResourceCleanup {

    private static final int INVALID_DESTINATION_PORT = 0;

    private final IpAndPortBlockingRules destinationBlockingRules;
    private final DnsForwardingPolicy dnsForwardingPolicy;
    private final NetworkDiagnostics networkDiagnostics;

    public interface NetworkEventListener {

        void recordNetworkEvent(String eventType, String eventDetails);
    }

    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRulesText, String upstreamDnsResolver,
            SocketProtection socketProtection, NetworkEventListener networkEventListener) throws IOException {
        this(domainBlockingRulesText, destinationBlockingRulesText, new UpstreamDnsTransport(upstreamDnsResolver, socketProtection),
            networkEventListener);
    }

    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRulesText,
        UpstreamDnsTransport upstreamDnsResolver, NetworkEventListener networkEventListener) {

        DomainBlockingRules domainBlockingRules = new DomainBlockingRules(domainBlockingRulesText);
        this.destinationBlockingRules = new IpAndPortBlockingRules(destinationBlockingRulesText);
        networkDiagnostics = new NetworkDiagnostics(networkEventListener);
        dnsForwardingPolicy = new DnsForwardingPolicy(domainBlockingRules, upstreamDnsResolver, networkDiagnostics);
    }

    public boolean isDestinationConnectionAllowed(SocksEndpointAddress destinationEndpoint) {

        if (isInvalidOrBlockedDestination(destinationEndpoint)) {
            networkDiagnostics.recordNetworkEvent("BLOCK", destinationEndpoint.toString());
            return false;
        }
        return true;
    }

    private boolean isInvalidOrBlockedDestination(SocksEndpointAddress destinationEndpoint) {

        return destinationEndpoint.endpointPortNumber == INVALID_DESTINATION_PORT
            || destinationBlockingRules.isDestinationBlockedByIpOrPort(destinationEndpoint.endpointIpAddress, destinationEndpoint.endpointPortNumber);
    }

    public byte[] resolveDnsQueryWithBlockingRules(byte[] dnsQueryBytes) throws IOException {

        return dnsForwardingPolicy.resolveQueryWithDomainBlockingRules(dnsQueryBytes);
    }

    public void recordNetworkEvent(String eventType, String eventDetails) {

        networkDiagnostics.recordNetworkEvent(eventType, eventDetails);
    }

    public void recordNetworkFailure(NetworkFailureReason networkFailureReason) {

        networkDiagnostics.recordNetworkFailure(networkFailureReason);
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        return dnsForwardingPolicy.requestResourceCleanup();
    }

    public void close() throws IOException {

        dnsForwardingPolicy.close();
    }
}
