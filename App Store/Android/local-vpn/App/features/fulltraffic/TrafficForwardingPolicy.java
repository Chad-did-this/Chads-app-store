package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import java.io.Closeable;
import java.io.IOException;

public final class TrafficForwardingPolicy implements Closeable {
    private final IpAndPortBlockingRules destinationBlockingRules;
    private final DnsForwardingPolicy dnsForwardingPolicy;
    private final NetworkDiagnostics networkDiagnostics;

    public interface Events {

        void recordNetworkEvent(String eventType, String eventDetails);
    }


    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRules, String upstreamDnsResolver,
            SocketProtection socketProtection, Events networkEventListener) throws IOException {
        this(domainBlockingRulesText, destinationBlockingRules, new UpstreamDnsTransport(upstreamDnsResolver, socketProtection), networkEventListener);
    }

    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRules, UpstreamDnsTransport upstreamDnsResolver, Events networkEventListener) {
        DomainBlockingRules domainBlockingRules = new DomainBlockingRules(domainBlockingRulesText);
        this.destinationBlockingRules = new IpAndPortBlockingRules(destinationBlockingRules);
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

        return destinationEndpoint.endpointPortNumber == 0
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
    public void close() throws IOException {
        dnsForwardingPolicy.close();
    }
}
