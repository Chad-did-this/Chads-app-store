package checks.dns;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import java.util.Arrays;

public final class DnsUpstreamChecks {
    private DnsUpstreamChecks() {}

    public static void controlledResponse() throws Exception {
        try (DnsReplyFixture fixture = new DnsReplyFixture(false)) {
            byte[] query = DnsQueryFixture.example();
            byte[] response = ProxyFixture.policy("", "").dns(query);
            fixture.awaitCompletion();

            byte[] expected = Arrays.copyOf(query, query.length);
            expected[2] = (byte) 0x81;
            expected[3] = (byte) 0x80;
            TestExpectations.equalBytes(expected, response, "Controlled DNS response preserved");
        }
    }

    public static void rejectMismatchedQuestion() throws Exception {
        try (DnsReplyFixture fixture = new DnsReplyFixture(true)) {
            byte[] response = ProxyFixture.policy("", "").dns(DnsQueryFixture.example());
            fixture.awaitCompletion();
            TestExpectations.equal(2, response[3] & 15,
                "D04: response with a different QTYPE must not be accepted as successful DNS");
        }
    }
}
