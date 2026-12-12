package checks.lifecycle;

import checks.dns.DnsQueryFixture;
import checks.dns.DnsServerFixture;
import checks.support.LoopbackProtection;
import checks.support.TestExpectations;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.data.DnsTrafficObserver;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnStatisticsSnapshot;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.forward.NetworkDiagnostics;
import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ExactObservationChecks {

    private ExactObservationChecks() {}

    public static void sampledLogsNeverSampleStatistics() {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        AtomicInteger logged = new AtomicInteger();
        NetworkDiagnostics diagnostics = new NetworkDiagnostics(new TrafficForwardingPolicy.NetworkEventListener() {
            @Override
            public void recordNetworkFailureOccurrence(NetworkFailureReason reason) {

                VpnSessionStatistics.recordNetworkFailure(token, reason);
            }

            @Override
            public void recordNetworkEvent(String kind, String details) {

                logged.incrementAndGet();
                throw new IllegalStateException("Controlled broken logger");
            }
        });

        for (int index = 0; index < 100000; index++) {
            diagnostics.recordNetworkFailure(NetworkFailureReason.ADMISSION_FULL);
        }

        TestExpectations.equal(100000, VpnSessionStatistics.getStatisticsSnapshot().networkErrors,
            "Every occurrence counted independently of failed sampled logs");
        TestExpectations.equal(17, logged.get(), "Repetitive logs stay sampled");
        diagnostics.recordNetworkFailure(NetworkFailureReason.EXPECTED_EOF);
        TestExpectations.equal(100000, VpnSessionStatistics.getStatisticsSnapshot().networkErrors, "Normal EOF is not an error");
        token.cancel();
    }

    public static void canceledLogsAndPrivateExport() {

        VpnActivityLog.clearActivityLog();
        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnActivityLog.recordActivityLogEvent(token, "DNS ALLOW", "private.example 192.0.2.1\nFORGED ENTRY");
        String local = VpnActivityLog.getActivityLogText();
        String shared = VpnActivityLog.getShareableActivityLogText();
        TestExpectations.require(local.contains("private.example"), "Local details remain available");
        TestExpectations.require(!shared.contains("private.example") && !shared.contains("192.0.2.1"), "Default export hides destinations");
        TestExpectations.equal(2, local.split("\n").length, "Details cannot forge additional event rows");
        long revision = VpnActivityLog.getActivityLogRevision();
        token.cancel();
        VpnActivityLog.recordActivityLogEvent(token, "DNS ALLOW", "retired.example");
        TestExpectations.equal(revision, VpnActivityLog.getActivityLogRevision(), "Retired worker cannot add logs");
        VpnActivityLog.clearActivityLog();
    }

    public static void concurrentSnapshotsRemainCoherent() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread writer = new Thread(() -> {
            try {
                for (int value = 1; value <= 20000; value++) {
                    VpnSessionStatistics.updateTransferredByteTotals(token, value, value * 2L, false);
                    VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.UDP_DATAGRAM_FORWARDED);
                }
            } catch (Throwable unexpected) {
                failure.set(unexpected);
            }
        });
        writer.start();

        do {
            VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(snapshot.forwardedSentBytes * 2, snapshot.forwardedReceivedBytes, "Byte pair belongs to one sample");
            TestExpectations.equal(snapshot.allowedEvents, snapshot.getOutcomeCount(NetworkOutcome.UDP_DATAGRAM_FORWARDED),
                "Aggregate and detailed count belong to one observation");
        } while (writer.isAlive());

        writer.join(2000);
        TestExpectations.require(failure.get() == null, "Concurrent writer completed");
        VpnStatisticsSnapshot retained = VpnSessionStatistics.getStatisticsSnapshot();
        TestExpectations.equal(20000, retained.allowedEvents, "No lost events");
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.UDP_DATAGRAM_FORWARDED);
        TestExpectations.equal(20000, retained.getOutcomeCount(NetworkOutcome.UDP_DATAGRAM_FORWARDED), "Snapshot arrays are immutable copies");
        token.cancel();
    }

    public static void dnsRetryBytesAndFinalIsolation() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        byte[] query = DnsQueryFixture.example();
        DnsTrafficObserver observer = new DnsTrafficObserver() {
            @Override
            public void recordDnsPayloadBytes(DnsPayloadDirection direction, int bytes) {

                VpnSessionStatistics.recordDnsPayloadBytes(token, direction, bytes);
            }
        };

        try (DnsServerFixture fixture = new DnsServerFixture(DnsServerFixture::truncated, (request, out) -> {
            byte[] response = DnsServerFixture.response(request);
            out.writeShort(response.length);
            out.write(response);
            out.flush();
        }); UpstreamDnsTransport resolver = new UpstreamDnsTransport(fixture.endpoint(), new LoopbackProtection(), 2000, observer)) {

            resolver.resolveQueryUsingUpstreamDnsServer(query);
            VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(query.length * 2L, snapshot.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY),
                "UDP query and identical TCP retry both counted without framing");
            TestExpectations.equal(query.length * 2L, snapshot.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_RESPONSE),
                "Truncated UDP and full TCP payload both counted without framing");
            token.cancel();
            VpnSessionStatistics.updateFinalDnsPayloadTotals(token, resolver.getUpstreamQueryPayloadBytes(), resolver.getUpstreamResponsePayloadBytes());
            VpnSessionCancellationToken next = new VpnSessionCancellationToken();
            VpnSessionStatistics.resetStatisticsForNewSession(next);
            VpnSessionStatistics.updateFinalDnsPayloadTotals(token, 9000, 9000);
            TestExpectations.equal(0, VpnSessionStatistics.getStatisticsSnapshot().getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY),
                "Retired final DNS totals cannot overwrite replacement session");
            next.cancel();
        }
    }
}
