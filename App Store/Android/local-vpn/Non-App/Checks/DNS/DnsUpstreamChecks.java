package checks.dns;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import java.util.Arrays;
import java.net.InetSocketAddress;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import checks.support.LoopbackProtection;

public final class DnsUpstreamChecks {
    private DnsUpstreamChecks() {}

    private static TrafficForwardingPolicy policy(DnsReplyFixture fixture) throws Exception {
        UpstreamDnsTransport resolver = new UpstreamDnsTransport(new InetSocketAddress(ProxyFixture.loopback(), fixture.port()),
            new LoopbackProtection(), 2500);
        return new TrafficForwardingPolicy("", "", resolver, (kind, detail) -> {});
    }

    public static void controlledResponse() throws Exception {
        try (DnsReplyFixture fixture = new DnsReplyFixture(false);
             TrafficForwardingPolicy policy = policy(fixture)) {
            byte[] query = DnsQueryFixture.example();
            byte[] response = policy.resolveDnsQueryWithBlockingRules(query);
            fixture.awaitCompletion();

            byte[] expected = Arrays.copyOf(query, query.length);
            expected[2] = (byte) 0x81;
            expected[3] = (byte) 0x80;
            TestExpectations.equalBytes(expected, response, "Controlled DNS response preserved");
        }
    }

    public static void rejectMismatchedQuestion() throws Exception {
        try (DnsReplyFixture fixture = new DnsReplyFixture(true);
             TrafficForwardingPolicy policy = policy(fixture)) {
            byte[] response = policy.resolveDnsQueryWithBlockingRules(DnsQueryFixture.example());
            fixture.awaitCompletion();
            TestExpectations.equal(2, response[3] & 15,
                "D04: response with a different QTYPE must not be accepted as successful DNS");
        }
    }
}
