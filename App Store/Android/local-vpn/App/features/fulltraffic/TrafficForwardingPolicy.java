package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import java.io.IOException;
import java.util.function.Consumer;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.DnsTrafficObserver;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.forward.IpAndPortBlockingRules.DestinationBlockReason;

public final class TrafficForwardingPolicy implements AsyncResourceCleanup {

    private static final int INVALID_DESTINATION_PORT = 0;

    private final IpAndPortBlockingRules destinationBlockingRules;
    private final DnsForwardingPolicy dnsForwardingPolicy;
    private final NetworkDiagnostics networkDiagnostics;

    public interface NetworkEventListener extends DnsTrafficObserver {

        void recordNetworkEvent(String eventType, String eventDetails);

        default void recordNetworkFailureOccurrence(NetworkFailureReason reason) {}

        default void recordNetworkOutcome(NetworkOutcome outcome) {}

        default void recordDnsReplyWritten(int payloadBytes) {

            recordNetworkOutcome(NetworkOutcome.DNS_REPLY_WRITTEN);
            recordDnsPayloadBytes(DnsPayloadDirection.CLIENT_REPLY_WRITTEN, payloadBytes);
        }
    }

    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRulesText, String upstreamDnsResolver,
            SocketProtection socketProtection, NetworkEventListener networkEventListener) throws IOException {
        this(domainBlockingRulesText, destinationBlockingRulesText, new UpstreamDnsTransport(upstreamDnsResolver, socketProtection, networkEventListener),
            networkEventListener);
    }

    public TrafficForwardingPolicy(String domainBlockingRulesText, String destinationBlockingRulesText,
        UpstreamDnsTransport upstreamDnsResolver, NetworkEventListener networkEventListener) throws IOException {

        DomainBlockingRules domainBlockingRules = new DomainBlockingRules(domainBlockingRulesText);
        this.destinationBlockingRules = new IpAndPortBlockingRules(destinationBlockingRulesText);
        networkDiagnostics = new NetworkDiagnostics(networkEventListener);
        dnsForwardingPolicy = new DnsForwardingPolicy(domainBlockingRules, upstreamDnsResolver, networkDiagnostics,
            () -> isDestinationConnectionAllowed(new SocksEndpointAddress(
                upstreamDnsResolver.getUpstreamResolverEndpoint().getAddress(),
                upstreamDnsResolver.getUpstreamResolverEndpoint().getPort())));
    }

    public boolean isDestinationConnectionAllowed(SocksEndpointAddress destinationEndpoint) {

        if (destinationEndpoint.endpointPortNumber == INVALID_DESTINATION_PORT) {
            networkDiagnostics.recordNetworkFailure(NetworkFailureReason.MALFORMED_REQUEST);
            return false;
        }

        DestinationBlockReason blockReason = destinationBlockingRules.getDestinationBlockReason(
            destinationEndpoint.endpointIpAddress, destinationEndpoint.endpointPortNumber);

        if (blockReason == DestinationBlockReason.NONE) {
            return true;
        }

        networkDiagnostics.recordNetworkOutcome(blockReason == DestinationBlockReason.PORT
            ? NetworkOutcome.PORT_RULE_BLOCKED : NetworkOutcome.IP_RULE_BLOCKED);
        networkDiagnostics.recordNetworkEvent("BLOCK", blockReason + " " + destinationEndpoint);
        return false;
    }

    public byte[] resolveDnsQueryWithBlockingRules(byte[] dnsQueryBytes) throws IOException {

        return dnsForwardingPolicy.resolveQueryWithDomainBlockingRules(dnsQueryBytes);
    }

    public void submitDnsQueryWithBlockingRules(byte[] dnsQueryBytes, Consumer<byte[]> returnDnsResponse) {

        dnsForwardingPolicy.submitDnsQuery(dnsQueryBytes, returnDnsResponse);
    }

    public void recordNetworkEvent(String eventType, String eventDetails) {

        networkDiagnostics.recordNetworkEvent(eventType, eventDetails);
    }

    public void recordNetworkOutcome(NetworkOutcome outcome) {

        networkDiagnostics.recordNetworkOutcome(outcome);
    }

    public void recordDnsReplyWritten(int payloadBytes) {

        networkDiagnostics.recordDnsReplyWritten(payloadBytes);
    }

    public void recordNetworkFailure(NetworkFailureReason networkFailureReason) {

        networkDiagnostics.recordNetworkFailure(networkFailureReason);
    }

    public long getUpstreamQueryPayloadBytes() {

        return dnsForwardingPolicy.getUpstreamQueryPayloadBytes();
    }

    public long getUpstreamResponsePayloadBytes() {

        return dnsForwardingPolicy.getUpstreamResponsePayloadBytes();
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        return dnsForwardingPolicy.requestResourceCleanup();
    }

    public void close() throws IOException {

        dnsForwardingPolicy.close();
    }
}
