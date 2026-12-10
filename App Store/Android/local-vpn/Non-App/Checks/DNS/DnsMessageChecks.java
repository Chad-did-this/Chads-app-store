package checks.dns;

import com.chads.localvpn.dns.DnsQueryMessage;
import checks.support.TestExpectations;
import java.util.Arrays;

public final class DnsMessageChecks {
    private DnsMessageChecks() {}

    public static void messageParsing() {
        byte[] query = DnsQueryFixture.example();
        DnsQueryMessage message = DnsQueryMessage.parseDnsQuery(query);
        TestExpectations.require(message != null, "Valid example question parses");
        TestExpectations.require("example.com".equals(message.requestedDomainName), "Question name is preserved");
        TestExpectations.equal(0x83, message.createDnsFailureResponse(query, 3)[3] & 255, "Denial response flags");
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(Arrays.copyOf(query, 15)) == null,
            "Truncated question must be rejected");
    }

    public static void rootQuestionRequirement() {
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(DnsQueryFixture.root()) != null,
            "D04: valid root-name NS question is rejected");
    }
}
