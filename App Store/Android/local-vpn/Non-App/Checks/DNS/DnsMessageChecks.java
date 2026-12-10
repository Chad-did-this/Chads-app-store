package checks.dns;

import com.chads.localvpn.dns.DnsQueryMessage;
import checks.support.TestExpectations;
import java.util.Arrays;

public final class DnsMessageChecks {
    private DnsMessageChecks() {}

    public static void messageParsing() {
        byte[] query = DnsQueryFixture.example();
        DnsQueryMessage message = DnsQueryMessage.parse(query);
        TestExpectations.require(message != null, "Valid example question parses");
        TestExpectations.require("example.com".equals(message.name), "Question name is preserved");
        TestExpectations.equal(0x83, message.failure(query, 3)[3] & 255, "Denial response flags");
        TestExpectations.require(DnsQueryMessage.parse(Arrays.copyOf(query, 15)) == null,
            "Truncated question must be rejected");
    }

    public static void rootQuestionRequirement() {
        TestExpectations.require(DnsQueryMessage.parse(DnsQueryFixture.root()) != null,
            "D04: valid root-name NS question is rejected");
    }
}
