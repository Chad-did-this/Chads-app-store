package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnStatisticsSnapshot;
import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;

public final class FinalStatisticsChecks {

    private FinalStatisticsChecks() {}

    public static void failedCleanupIsIncompleteAndFinalTotalsFreeze() {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        VpnSessionStatistics.updateTransferredByteTotals(token, 20, 30, false);
        VpnSessionStatistics.markStatisticsStopping(token);
        token.cancel();
        VpnSessionStatistics.markStatisticsIncomplete(token);
        VpnStatisticsSnapshot incomplete = VpnSessionStatistics.getStatisticsSnapshot();
        TestExpectations.require(incomplete.sampleState == VpnStatisticsSnapshot.SampleState.INCOMPLETE, "Failed cleanup cannot claim final totals");
        TestExpectations.equal(20, incomplete.forwardedSentBytes, "Incomplete snapshot retains observed bytes");
        VpnSessionStatistics.markStatisticsStopping(token);
        VpnSessionStatistics.updateTransferredByteTotals(token, 40, 50, true);
        VpnSessionStatistics.updateFinalDnsPayloadTotals(token, 12, 17);
        VpnSessionStatistics.updateFinalDnsReplyTotals(token, 3, 21);
        VpnSessionStatistics.markStatisticsFinal(token);
        VpnSessionStatistics.updateTransferredByteTotals(token, 9000, 9000, true);
        VpnSessionStatistics.updateFinalDnsPayloadTotals(token, 9000, 9000);
        VpnSessionStatistics.updateFinalDnsReplyTotals(token, 9000, 9000);
        VpnSessionStatistics.markStatisticsIncomplete(token);
        VpnStatisticsSnapshot completed = VpnSessionStatistics.getStatisticsSnapshot();
        TestExpectations.require(completed.sampleState == VpnStatisticsSnapshot.SampleState.FINAL, "Final state cannot regress");
        TestExpectations.equal(40, completed.forwardedSentBytes, "Final ordinary payload totals frozen");
        TestExpectations.equal(12, completed.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY), "Final DNS totals frozen");
        TestExpectations.equal(3, completed.getOutcomeCount(NetworkOutcome.DNS_REPLY_WRITTEN), "Late post-cancel write count sampled before finalization");
        TestExpectations.equal(21, completed.getDnsPayloadBytes(DnsPayloadDirection.CLIENT_REPLY_WRITTEN), "Final client reply payload bytes frozen");
        VpnSessionCancellationToken next = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(next);
        VpnSessionStatistics.markStatisticsFinal(token);
        TestExpectations.require(VpnSessionStatistics.getStatisticsSnapshot().sampleState == VpnStatisticsSnapshot.SampleState.LIVE,
            "Old cleanup cannot finalize replacement statistics");
        next.cancel();
    }

    public static void dnsReplyCountAndBytesAreOneAtomicObservation() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        Thread writer = new Thread(() -> {
            for (int index = 0; index < 10000; index++) {
                VpnSessionStatistics.recordDnsReplyWritten(token, 7);
            }
        });
        writer.start();

        do {
            VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(snapshot.getOutcomeCount(NetworkOutcome.DNS_REPLY_WRITTEN) * 7,
                snapshot.getDnsPayloadBytes(DnsPayloadDirection.CLIENT_REPLY_WRITTEN), "DNS count and bytes come from one locked update");
        } while (writer.isAlive());

        writer.join(1000);
        TestExpectations.equal(10000, VpnSessionStatistics.getStatisticsSnapshot().getOutcomeCount(NetworkOutcome.DNS_REPLY_WRITTEN), "No lost DNS deliveries");
        token.cancel();
    }

    public static void classifiedDropsAndExpectedTerminationStayDistinct() {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.FIREWALL_PACKET_DROPPED);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.UNSUPPORTED_PACKET_DROPPED);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.INVALID_UDP_PACKET_DROPPED);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.UNEXPECTED_UDP_SOURCE_DROPPED);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.POLICY_PACKET_DROPPED);
        VpnSessionStatistics.recordNetworkOutcome(token, NetworkOutcome.DNS_QUEUE_PACKET_DROPPED);
        VpnSessionStatistics.recordNetworkFailure(token, NetworkFailureReason.EXPECTED_EOF);
        VpnSessionStatistics.recordNetworkFailure(token, NetworkFailureReason.UDP_IDLE_TIMEOUT);
        VpnSessionStatistics.recordNetworkFailure(token, NetworkFailureReason.TCP_IDLE_TIMEOUT);
        VpnStatisticsSnapshot snapshot = VpnSessionStatistics.getStatisticsSnapshot();
        TestExpectations.equal(6, snapshot.droppedPackets, "Each classified packet discard contributes once");
        TestExpectations.equal(6, snapshot.getOutcomeCount(NetworkOutcome.PACKET_DROPPED), "Aggregate matches classified drops");
        TestExpectations.equal(0, snapshot.networkErrors, "Expected idle expiry is not a network error");
        TestExpectations.equal(0, snapshot.blockedEvents, "Discard classification does not invent a policy denial");
        token.cancel();
    }
}
