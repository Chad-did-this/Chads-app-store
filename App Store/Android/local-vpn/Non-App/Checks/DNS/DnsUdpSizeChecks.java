package checks.dns;

import checks.support.TestExpectations;
import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.DnsResponseValidator;
import com.chads.localvpn.dns.DnsUdpResponseSizer;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

public final class DnsUdpSizeChecks {

    private DnsUdpSizeChecks() {}

    private static byte[] queryWithEdns(int advertisedBytes) {

        byte[] ordinary = DnsQueryFixture.example();
        byte[] query = Arrays.copyOf(ordinary, ordinary.length + 11);
        query[11] = 1;
        DnsQueryMessage.writeUnsigned16BitValue(query, ordinary.length + 1, 41);
        DnsQueryMessage.writeUnsigned16BitValue(query, ordinary.length + 3, advertisedBytes);
        query[ordinary.length + 7] = (byte) 128;
        return query;
    }

    private static byte[] largeResponse(byte[] query, int payloadBytes) throws Exception {

        int questionEnd = DnsQueryMessage.parseDnsQuery(query).questionEndByteOffset;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        byte[] headerAndQuestion = Arrays.copyOf(DnsServerFixture.response(query), questionEnd);
        headerAndQuestion[7] = 1;
        headerAndQuestion[3] |= 32;
        output.write(headerAndQuestion);
        output.writeShort(0xc00c);
        output.writeShort(16);
        output.writeShort(1);
        output.writeInt(0);
        output.writeShort(payloadBytes);
        output.write(new byte[payloadBytes]);
        output.write(query, questionEnd, query.length - questionEnd);
        byte[] response = bytes.toByteArray();
        DnsResponseValidator.validateCompleteResponse(query, response);
        return response;
    }

    public static void legacyBudgetAndNegativeReply() throws Exception {

        byte[] query = DnsQueryFixture.example();
        byte[] response = DnsUdpResponseSizer.limitResponseToClientBudget(query, largeResponse(query, 600), 1472);
        TestExpectations.require((response[2] & 2) != 0, "Legacy UDP reply has TC set rather than SERVFAIL");
        TestExpectations.equal(query.length, response.length, "Complete original question retained");
        TestExpectations.equal(0, response[3] & 32, "Truncated reply does not claim authenticated data");
        TestExpectations.equal(0, DnsQueryMessage.readUnsigned16BitValue(response, 6), "No partial answer record");
        DnsResponseValidator.validateResponseQuestion(query, response);
        byte[] negative = DnsQueryMessage.parseDnsQuery(query).createDnsFailureResponse(query, 3);
        TestExpectations.equalBytes(negative, DnsUdpResponseSizer.limitResponseToClientBudget(query, negative, 1472),
            "Valid negative answer remains unchanged");
    }

    public static void ednsAndMtuBudgets() throws Exception {

        byte[] query = queryWithEdns(1232);
        byte[] fitting = largeResponse(query, 800);
        TestExpectations.equalBytes(fitting, DnsUdpResponseSizer.limitResponseToClientBudget(query, fitting, 1472),
            "EDNS permits a complete response above 512 bytes");
        query = queryWithEdns(4096);
        byte[] truncated = DnsUdpResponseSizer.limitResponseToClientBudget(query, largeResponse(query, 2000), 1472);
        int questionEnd = DnsQueryMessage.parseDnsQuery(query).questionEndByteOffset;
        TestExpectations.require((truncated[2] & 2) != 0 && truncated.length <= 1472, "MTU bounds EDNS reply");
        TestExpectations.equal(1, DnsQueryMessage.readUnsigned16BitValue(truncated, 10), "Truncated EDNS reply retains OPT");
        TestExpectations.equal(41, DnsQueryMessage.readUnsigned16BitValue(truncated, questionEnd + 1), "OPT type");
        TestExpectations.equal(1472, DnsQueryMessage.readUnsigned16BitValue(truncated, questionEnd + 3), "Responder capability");
        TestExpectations.equal(128, truncated[questionEnd + 7] & 128, "DNSSEC OK flag retained");
        byte[] smallEdns = queryWithEdns(128);
        TestExpectations.require((DnsUdpResponseSizer.limitResponseToClientBudget(smallEdns,
            largeResponse(smallEdns, 600), 1472)[2] & 2) != 0, "Sub-512 EDNS uses the 512 minimum");
    }

    public static void malformedEdnsRejected() throws Exception {

        byte[] oneOpt = queryWithEdns(1232);
        int questionEnd = DnsQueryMessage.parseDnsQuery(oneOpt).questionEndByteOffset;
        byte[] duplicate = Arrays.copyOf(oneOpt, oneOpt.length + 11);
        duplicate[11] = 2;
        System.arraycopy(oneOpt, questionEnd, duplicate, oneOpt.length, 11);
        boolean rejected = false;

        try {
            DnsUdpResponseSizer.limitResponseToClientBudget(duplicate, DnsServerFixture.response(duplicate), 1472);
        } catch (IOException expected) {
            rejected = true;
        }

        TestExpectations.require(rejected, "Duplicate OPT records cannot choose conflicting budgets");
    }
}
