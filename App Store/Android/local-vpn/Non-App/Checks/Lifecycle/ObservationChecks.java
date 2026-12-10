package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.core.resources.ResourceCleanupErrorCollector;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public final class ObservationChecks {
    private ObservationChecks() {}

    public static void retiredMetricsAndIndependentLogClear() {
        VpnSessionCancellationToken old = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(old);
        VpnSessionStatistics.recordNetworkEventStatistics(old, "ALLOW");
        old.cancel();
        VpnSessionCancellationToken current = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(current);
        VpnSessionStatistics.recordNetworkEventStatistics(current, "ALLOW");
        VpnSessionStatistics.recordNetworkEventStatistics(old, "ALLOW");
        VpnSessionStatistics.updateTransferredByteTotals(old, 1000, 1000, true);
        VpnActivityLog.recordActivityLogEvent(current, "TEST", "synthetic");
        VpnActivityLog.clearActivityLog();
        TestExpectations.equal(1, VpnSessionStatistics.allowedEventCount.get(), "Old session and log clear cannot corrupt current count");
        TestExpectations.equal(0, VpnSessionStatistics.totalForwardedSentBytes, "Old final sample rejected");
        current.cancel();
    }

    public static void boundedDatedSessionLog() {
        VpnActivityLog.clearActivityLog();
        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        for (int index = 0; index < 501; index++) VpnActivityLog.recordActivityLogEvent(token, "TEST", "synthetic");
        String snapshot = VpnActivityLog.getActivityLogText();
        TestExpectations.require(snapshot.startsWith("Evicted events: 1\n"), "Eviction is visible");
        TestExpectations.require(snapshot.contains("session=" + token.sessionGenerationId), "Session identity exported");
        String event = snapshot.split("\n")[1];
        java.time.OffsetDateTime.parse(event.substring(0, event.indexOf(' ')));
        TestExpectations.equal(501, snapshot.split("\n").length, "Five hundred events retained");
        VpnActivityLog.clearActivityLog();
        token.cancel();
    }

    public static void immutableConfigAndUnknownMode() {
        Set<String> apps = new HashSet<>();
        apps.add("synthetic.one");
        Map<String, Object> values = new HashMap<>();
        values.put("mode", "full"); values.put("apps", apps);
        VpnConfiguration config = new VpnConfiguration(values);
        apps.clear(); values.put("mode", "dns");
        TestExpectations.require(config.operatingMode == VpnOperatingMode.FULL && config.blockedApplicationPackages.size() == 1, "Active snapshot does not follow later edits");
        values.put("mode", "unknown");
        boolean rejected = false;
        try { new VpnConfiguration(values); } catch (IllegalArgumentException expected) { rejected = true; }
        TestExpectations.require(rejected, "Unknown mode rejected rather than starting another mode");
    }

    public static void independentCleanup() throws Exception {
        ResourceCleanupErrorCollector cleanup = new ResourceCleanupErrorCollector();
        AtomicLong closed = new AtomicLong();
        cleanup.attemptResourceCleanup(() -> { throw new IOException("Synthetic close failure"); });
        cleanup.attemptResourceCleanup(closed::incrementAndGet);
        cleanup.attemptResourceCleanup(closed::incrementAndGet);
        boolean reported = false;
        try { cleanup.throwCollectedCleanupErrors(); } catch (IOException expected) { reported = true; }
        TestExpectations.require(reported, "Cleanup failure retained");
        TestExpectations.equal(2, closed.get(), "Other resources still cleaned");
    }

    public static void staleServiceStatusRejected() {
        VpnSessionLifecycleManager first = new VpnSessionLifecycleManager(Runnable::run, VpnRuntimeStatus::publishRuntimeStatusIfNewer);
        VpnSessionLifecycleManager second = new VpnSessionLifecycleManager(Runnable::run, VpnRuntimeStatus::publishRuntimeStatusIfNewer);
        long owner = second.getCurrentLifecycleStatus().serviceOwnerId;
        first.requestVpnSessionStop("Late old service stop");
        TestExpectations.equal(owner, VpnRuntimeStatus.getCurrentRuntimeStatus().serviceOwnerId, "Old service cannot overwrite current UI authority");
    }
}
