package checks.dns;

import checks.support.LoopbackProtection;
import checks.support.TestExpectations;
import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.DnsResponseValidator;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.SocksDnsOverTcpSession;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public final class DnsRepairChecks {
    private DnsRepairChecks() {}

    private static UpstreamDnsTransport transport(DnsServerFixture fixture, int budget) {
        return new UpstreamDnsTransport(fixture.endpoint(), new LoopbackProtection(), budget);
    }

    public static void nameBoundsAndBinaryLabels() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(Arrays.copyOf(DnsQueryFixture.example(), 12));
        for (int length : new int[] {63, 63, 63, 61}) {
            bytes.write(length);
            for (int index = 0; index < length; index++) bytes.write('a');
        }
        bytes.write(new byte[] {0, 0, 1, 0, 1});
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(bytes.toByteArray()) != null, "255-octet DNS name accepted");
        byte[] invalid = bytes.toByteArray();
        invalid[12] = 64;
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(invalid) == null, "Reserved label form rejected");
        byte[] loop = DnsQueryFixture.example();
        loop[12] = (byte) 0xc0; loop[13] = 12;
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(loop) == null, "Compression self-loop rejected");
        byte[] binary = {1,2,1,0,0,1,0,0,0,0,0,0,1,'.',0,0,1,0,1};
        TestExpectations.require("\\046".equals(DnsQueryMessage.parseDnsQuery(binary).requestedDomainName), "Literal dot inside label is escaped");
        TestExpectations.require(DnsQueryMessage.parseDnsQuery(null) == null, "Null query rejected");
        TestExpectations.require(Ipv4DnsPacket.parseIpv4UdpDnsQueryPacket(new byte[12], 28) == null, "Caller length cannot exceed packet buffer");
    }

    public static void responseCorrelationAndStructure() throws Exception {
        byte[] query = DnsQueryFixture.example();
        byte[] response = DnsServerFixture.response(query);
        DnsResponseValidator.validateCompleteResponse(query, response);
        byte[] upper = response.clone(); upper[13] = 'E';
        DnsResponseValidator.validateCompleteResponse(query, upper);
        for (int index : new int[] {0, 13, query.length - 1, query.length - 3, 4}) {
            byte[] mismatch = response.clone(); mismatch[index] ^= 1;
            rejects(query, mismatch);
        }
        byte[] wrongDirection = response.clone(); wrongDirection[2] &= 127;
        rejects(query, wrongDirection);
        byte[] wrongOpcode = response.clone(); wrongOpcode[2] |= 8;
        rejects(query, wrongOpcode);
        byte[] missingRecord = response.clone(); missingRecord[7] = 1;
        rejects(query, missingRecord);
        rejects(query, Arrays.copyOf(response, response.length + 1));
        byte[] addressRecord = Arrays.copyOf(response, response.length + 16);
        int start = response.length;
        addressRecord[7] = 1;
        addressRecord[start] = (byte) 0xc0; addressRecord[start + 1] = 12;
        addressRecord[start + 3] = 1; addressRecord[start + 5] = 1;
        addressRecord[start + 11] = 4;
        DnsResponseValidator.validateCompleteResponse(query, addressRecord);
        addressRecord[start + 11] = 5;
        rejects(query, addressRecord);
        byte[] nxdomain = response.clone(); nxdomain[3] = (byte) 0x83;
        DnsResponseValidator.validateCompleteResponse(query, nxdomain);
        DnsResponseValidator.validateCompleteResponse(DnsQueryFixture.root(), DnsServerFixture.response(DnsQueryFixture.root()));
        validateKnownRecordStructures(query);
        validateOptRecordStructures(query);
    }

    private static byte[] appendRecord(byte[] message, int sectionCountOffset,
            boolean rootOwner, int recordType, byte[] data) throws Exception {

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        byte[] headerAndRecords = message.clone();
        int count = DnsQueryMessage.readUnsigned16BitValue(headerAndRecords, sectionCountOffset);
        DnsQueryMessage.writeUnsigned16BitValue(headerAndRecords, sectionCountOffset, count + 1);
        output.write(headerAndRecords);

        if (rootOwner) {
            output.writeByte(0);
        } else {
            output.writeShort(0xc00c);
        }

        output.writeShort(recordType);
        output.writeShort(recordType == 41 ? 1232 : 1);
        output.writeInt(0);
        output.writeShort(data.length);
        output.write(data);
        return bytes.toByteArray();
    }

    private static void validateKnownRecordStructures(byte[] query) throws Exception {

        byte[] response = DnsServerFixture.response(query);
        byte[] mx = {0, 10, (byte) 0xc0, 12};
        byte[] srv = {0, 1, 0, 2, 0, 53, 1, 'a', 0};
        byte[] soa = new byte[24];
        soa[0] = (byte) 0xc0; soa[1] = 12;
        soa[2] = (byte) 0xc0; soa[3] = 12;
        byte[] txt = {2, 'a', 'b', 0, 1, 'c'};

        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 6, false, 15, mx));
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 6, false, 33, srv));
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 8, false, 6, soa));
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 6, false, 16, txt));
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 6, false, 39, new byte[] {1, 'a', 0}));
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 6, false, 65280, new byte[] {127}));

        rejects(query, appendRecord(response, 6, false, 15, new byte[] {0, 10}));
        rejects(query, appendRecord(response, 6, false, 15, Arrays.copyOf(mx, mx.length + 1)));
        rejects(query, appendRecord(response, 6, false, 33, Arrays.copyOf(srv, srv.length - 1)));
        rejects(query, appendRecord(response, 8, false, 6, Arrays.copyOf(soa, soa.length - 1)));
        rejects(query, appendRecord(response, 8, false, 6, Arrays.copyOf(soa, soa.length + 1)));
        rejects(query, appendRecord(response, 6, false, 16, new byte[] {3, 'a'}));
        rejects(query, appendRecord(response, 6, false, 16, new byte[0]));
        rejects(query, appendRecord(response, 6, false, 39, new byte[] {0, 0}));
    }

    private static void validateOptRecordStructures(byte[] query) throws Exception {

        byte[] response = DnsServerFixture.response(query);
        byte[] option = {0, 12, 0, 2, 0, 0};
        byte[] validOpt = appendRecord(response, 10, true, 41, option);

        DnsResponseValidator.validateCompleteResponse(query, validOpt);
        DnsResponseValidator.validateCompleteResponse(query, appendRecord(response, 10, true, 41, new byte[0]));

        rejects(query, appendRecord(validOpt, 10, true, 41, new byte[0]));
        rejects(query, appendRecord(response, 6, true, 41, option));
        rejects(query, appendRecord(response, 8, true, 41, option));
        rejects(query, appendRecord(response, 10, false, 41, option));
        rejects(query, appendRecord(response, 10, true, 41, new byte[] {0, 12, 0}));
        rejects(query, appendRecord(response, 10, true, 41, new byte[] {0, 12, 0, 2, 0}));
    }

    private static void rejects(byte[] query, byte[] response) throws Exception {
        boolean rejected = false;
        try { DnsResponseValidator.validateCompleteResponse(query, response); }
        catch (IOException expected) { rejected = true; }
        TestExpectations.require(rejected, "Malformed or unrelated DNS response rejected");
    }

    public static void sharedResolverParity() throws Exception {
        byte[] query = DnsQueryFixture.example();
        byte[] direct;
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::response, null);
             UpstreamDnsTransport resolver = transport(fixture, 2000)) {
            direct = resolver.resolveQueryUsingUpstreamDnsServer(query);
        }
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::response, null);
             TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "", transport(fixture, 2000), (kind, detail) -> {})) {
            TestExpectations.equalBytes(direct, policy.resolveDnsQueryWithBlockingRules(query), "Direct and policy path preserve the same reply");
        }
    }

    public static void tcpRetryUsesSameQuery() throws Exception {
        byte[] query = DnsQueryFixture.example();
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::truncated, (request, out) -> {
            byte[] response = DnsServerFixture.response(request);
            out.writeShort(response.length); out.write(response); out.flush();
        }); UpstreamDnsTransport resolver = transport(fixture, 2000)) {
            TestExpectations.equalBytes(DnsServerFixture.response(query), resolver.resolveQueryUsingUpstreamDnsServer(query), "Truncated UDP retries TCP");
            TestExpectations.equalBytes(query, fixture.awaitUdp(), "UDP carries original query");
            TestExpectations.equalBytes(query, fixture.awaitTcp(), "TCP carries identical original query");
        }
    }

    public static void malformedTcpRetryRejected() throws Exception {
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::truncated, (request, out) -> {
            byte[] response = DnsServerFixture.response(request); response[0] ^= 1;
            out.writeShort(response.length); out.write(response); out.flush();
        }); UpstreamDnsTransport resolver = transport(fixture, 2000)) {
            boolean rejected = false;
            try { resolver.resolveQueryUsingUpstreamDnsServer(DnsQueryFixture.example()); } catch (IOException expected) { rejected = true; }
            TestExpectations.require(rejected, "TCP fallback has the same correlation checks");
        }
    }

    public static void slowTcpCannotResetDeadline() throws Exception {
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::truncated, (request, out) -> {
            byte[] response = DnsServerFixture.response(request);
            out.writeShort(response.length); out.flush();
            for (byte value : response) {
                out.write(value); out.flush();
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(40));
                if (Thread.currentThread().isInterrupted()) return;
            }
        }); UpstreamDnsTransport resolver = transport(fixture, 180)) {
            long start = System.nanoTime();
            boolean expired = false;
            try { resolver.resolveQueryUsingUpstreamDnsServer(DnsQueryFixture.example()); }
            catch (SocketTimeoutException expected) { expired = true; }
            TestExpectations.require(expired, "Slow bytes cannot extend the whole DNS query deadline");
            TestExpectations.require(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(2), "Controlled deadline finishes within test guard");
            fixture.awaitTcp();
        }
    }

    public static void closeCancelsOutstandingQuery() throws Exception {
        try (DnsServerFixture fixture = new DnsServerFixture(request -> null, null);
             UpstreamDnsTransport resolver = transport(fixture, 10000)) {
            CompletableFuture<Boolean> result = new CompletableFuture<>();
            Thread worker = new Thread(() -> {
                try { resolver.resolveQueryUsingUpstreamDnsServer(DnsQueryFixture.example()); result.complete(false); }
                catch (IOException expected) { result.complete(true); }
            }, "test-retired-dns-query");
            worker.setDaemon(true); worker.start();
            try {
                fixture.awaitUdp();
                resolver.close();
                TestExpectations.require(result.get(2, TimeUnit.SECONDS), "Closing resolver cancels owned receive");
                boolean closed = false;
                try { resolver.resolveQueryUsingUpstreamDnsServer(DnsQueryFixture.example()); } catch (IOException expected) { closed = true; }
                TestExpectations.require(closed, "Closed resolver rejects new work");
            } finally {
                resolver.close(); worker.join(2000);
                TestExpectations.require(!worker.isAlive(), "Retired DNS worker reclaimed");
            }
        }
    }

    public static void largeTcpResponsePreserved() throws Exception {
        byte[] query = DnsQueryFixture.example();
        byte[] expected = Arrays.copyOf(DnsServerFixture.response(query), query.length + 5012);
        int record = query.length;
        expected[7] = 1;
        expected[record] = (byte) 0xc0; expected[record + 1] = 12;
        expected[record + 3] = 16; expected[record + 5] = 1;
        DnsQueryMessage.writeUnsigned16BitValue(expected, record + 10, 5000);
        int cursor = record + 12;
        while (cursor < expected.length) {
            int length = Math.min(255, expected.length - cursor - 1);
            expected[cursor++] = (byte) length;
            Arrays.fill(expected, cursor, cursor + length, (byte) 'v');
            cursor += length;
        }
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::truncated, (request, out) -> {
            out.writeShort(expected.length); out.write(expected); out.flush();
        }); UpstreamDnsTransport resolver = transport(fixture, 2000)) {
            TestExpectations.equalBytes(expected, resolver.resolveQueryUsingUpstreamDnsServer(query), "TCP response above the old 4096-byte limit is preserved");
        }
    }

    public static void persistentLargeTcpRequests() throws Exception {
        byte[] ordinary = DnsQueryFixture.example();
        byte[] large = Arrays.copyOf(ordinary, ordinary.length + 5011);
        large[11] = 1;
        int opt = ordinary.length;
        DnsQueryMessage.writeUnsigned16BitValue(large, opt + 1, 41);
        DnsQueryMessage.writeUnsigned16BitValue(large, opt + 3, 4096);
        DnsQueryMessage.writeUnsigned16BitValue(large, opt + 9, 5000);
        DnsQueryMessage.writeUnsigned16BitValue(large, opt + 11, 12);
        DnsQueryMessage.writeUnsigned16BitValue(large, opt + 13, 4996);
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        DataOutputStream framed = new DataOutputStream(wire);
        framed.writeShort(large.length); framed.write(large);
        byte[] root = DnsQueryFixture.root();
        framed.writeShort(root.length); framed.write(root);
        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::response, null, 2);
             TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "", transport(fixture, 2000), (kind, detail) -> {})) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            boolean ended = false;
            try {
                SocksDnsOverTcpSession.processDnsOverTcpSession(new DataInputStream(new ByteArrayInputStream(wire.toByteArray())),
                    new DataOutputStream(output), policy);
            } catch (EOFException expectedEnd) { ended = true; }
            TestExpectations.require(ended, "Persistent stream ends at controlled EOF");
            DataInputStream result = new DataInputStream(new ByteArrayInputStream(output.toByteArray()));
            TestExpectations.equal(large.length, result.readUnsignedShort(), "Large DNS TCP frame length");
            TestExpectations.equalBytes(DnsServerFixture.response(large), result.readNBytes(large.length), "Large DNS TCP frame preserved");
            TestExpectations.equal(root.length, result.readUnsignedShort(), "Second DNS frame remains aligned");
            TestExpectations.equalBytes(DnsServerFixture.response(root), result.readNBytes(root.length), "Persistent second query succeeds");
            TestExpectations.equal(0, result.available(), "No duplicate or trailing framed response");
        }
    }
}
