package checks.policy;

import checks.dns.DnsQueryFixture;
import checks.dns.DnsServerFixture;
import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnStatisticsSnapshot;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.net.InetAddress;

public final class ForwardingOutcomeChecks {

    private ForwardingOutcomeChecks() {}

    public static TrafficForwardingPolicy.NetworkEventListener measurements(VpnSessionCancellationToken token) {

        return measurements(token, () -> {});
    }

    public static TrafficForwardingPolicy.NetworkEventListener measurements(VpnSessionCancellationToken token,
            Runnable onReplyWritten) {

        return new TrafficForwardingPolicy.NetworkEventListener() {
            @Override
            public void recordNetworkEvent(String kind, String details) {}

            @Override
            public void recordNetworkOutcome(NetworkOutcome outcome) {

                VpnSessionStatistics.recordNetworkOutcome(token, outcome);
            }

            @Override
            public void recordNetworkFailureOccurrence(NetworkFailureReason reason) {

                VpnSessionStatistics.recordNetworkFailure(token, reason);
            }

            @Override
            public void recordDnsReplyWritten(int bytes) {

                VpnSessionStatistics.recordDnsReplyWritten(token, bytes);
                onReplyWritten.run();
            }

            @Override
            public void recordDnsPayloadBytes(DnsPayloadDirection direction, int bytes) {

                VpnSessionStatistics.recordDnsPayloadBytes(token, direction, bytes);
            }
        };
    }

    public static void ipPortAndInvalidRequestHaveDistinctOutcomes() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);

        try (TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "192.0.2.1 port:443", "127.0.0.1",
                new LoopbackProtection(), measurements(token))) {
            InetAddress blocked = InetAddress.getByAddress(new byte[] {(byte) 192, 0, 2, 1});
            TestExpectations.require(!policy.isDestinationConnectionAllowed(new SocksEndpointAddress(blocked, 80)), "IP block");
            TestExpectations.require(!policy.isDestinationConnectionAllowed(new SocksEndpointAddress(ProxyFixture.loopback(), 443)), "Port block");
            TestExpectations.require(!policy.isDestinationConnectionAllowed(new SocksEndpointAddress(blocked, 443)), "Overlapping block");
            TestExpectations.require(policy.isDestinationConnectionAllowed(new SocksEndpointAddress(ProxyFixture.loopback(), 80)), "Allowed control");
            TestExpectations.require(!policy.isDestinationConnectionAllowed(new SocksEndpointAddress(blocked, 0)), "Invalid port is rejected separately");
            VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(1, snapshot.getOutcomeCount(NetworkOutcome.IP_RULE_BLOCKED), "One IP reason");
            TestExpectations.equal(2, snapshot.getOutcomeCount(NetworkOutcome.PORT_RULE_BLOCKED), "Existing port-first overlap priority");
            TestExpectations.equal(3, snapshot.getOutcomeCount(NetworkOutcome.DESTINATION_BLOCKED), "Overlap contributes one aggregate denial");
            TestExpectations.equal(3, snapshot.blockedEvents, "No double counted block aggregate");
            TestExpectations.equal(1, snapshot.networkErrors, "Invalid input counted as malformed, not a policy denial");
        } finally {
            token.cancel();
        }
    }

    public static void effectiveResolverCannotBypassIpOrPortRules() throws Exception {

        for (boolean usePortRule : new boolean[] {false, true}) {
            VpnSessionCancellationToken token = new VpnSessionCancellationToken();
            VpnSessionStatistics.resetStatisticsForNewSession(token);

            try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::response, null);
                 UpstreamDnsTransport resolver = new UpstreamDnsTransport(fixture.endpoint(), new LoopbackProtection(), 1000);
                 TrafficForwardingPolicy policy = new TrafficForwardingPolicy("",
                     usePortRule ? "port:" + fixture.endpoint().getPort() : "127.0.0.1", resolver, measurements(token))) {

                byte[] response = policy.resolveDnsQueryWithBlockingRules(DnsQueryFixture.example());
                TestExpectations.equal(5, response[3] & 15, "Effective resolver denial returns REFUSED");
                TestExpectations.equal(0, resolver.getUpstreamQueryPayloadBytes(), "Blocked effective resolver receives no query");
                VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
                TestExpectations.equal(1, snapshot.getOutcomeCount(NetworkOutcome.DNS_UPSTREAM_BLOCKED), "DNS refusal is visible");
                TestExpectations.equal(1, snapshot.getOutcomeCount(usePortRule ? NetworkOutcome.PORT_RULE_BLOCKED : NetworkOutcome.IP_RULE_BLOCKED), "Precise resolver denial reason");
                TestExpectations.equal(1, snapshot.blockedEvents, "One denied query, one policy aggregate");
                TestExpectations.equal(0, snapshot.networkErrors, "Policy refusal is not a transport error");
            } finally {
                token.cancel();
            }
        }
    }

    public static void localDomainReplyNeedsNoAllowedUpstreamAndPermittedControlStillWorks() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);

        try (TrafficForwardingPolicy local = new TrafficForwardingPolicy("example.com", "127.0.0.1", "127.0.0.1",
                new LoopbackProtection(), measurements(token))) {
            TestExpectations.equal(3, local.resolveDnsQueryWithBlockingRules(DnsQueryFixture.example())[3] & 15,
                "Local domain denial does not need upstream access");
            TestExpectations.equal(0, VpnSessionStatistics.getStatisticsSnapshot().getOutcomeCount(NetworkOutcome.IP_RULE_BLOCKED),
                "No fictitious upstream attempt for a locally blocked query");
        }

        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::response, null);
             TrafficForwardingPolicy allowed = new TrafficForwardingPolicy("", "",
                 new UpstreamDnsTransport(fixture.endpoint(), new LoopbackProtection(), 1000), measurements(token))) {
            byte[] query = DnsQueryFixture.example();
            TestExpectations.equalBytes(DnsServerFixture.response(query), allowed.resolveDnsQueryWithBlockingRules(query),
                "Permitted resolver still works");
            fixture.awaitUdp();
        } finally {
            token.cancel();
        }
    }
}
