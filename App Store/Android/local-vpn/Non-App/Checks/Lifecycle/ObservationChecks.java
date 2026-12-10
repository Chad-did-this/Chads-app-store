package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.data.SessionMetrics;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnMode;
import com.chads.localvpn.core.resources.CleanupFailures;
import com.chads.localvpn.vpn.lifecycle.SessionToken;
import com.chads.localvpn.vpn.lifecycle.SessionLifecycle;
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
        SessionToken old = new SessionToken();
        SessionMetrics.begin(old);
        SessionMetrics.event(old, "ALLOW");
        old.cancel();
        SessionToken current = new SessionToken();
        SessionMetrics.begin(current);
        SessionMetrics.event(current, "ALLOW");
        SessionMetrics.event(old, "ALLOW");
        SessionMetrics.bytes(old, 1000, 1000, true);
        ActivityLog.add(current, "TEST", "synthetic");
        ActivityLog.clear();
        TestExpectations.equal(1, SessionMetrics.allowed.get(), "Old session and log clear cannot corrupt current count");
        TestExpectations.equal(0, SessionMetrics.sentBytes, "Old final sample rejected");
        current.cancel();
    }

    public static void boundedDatedSessionLog() {
        ActivityLog.clear();
        SessionToken token = new SessionToken();
        for (int index = 0; index < 501; index++) ActivityLog.add(token, "TEST", "synthetic");
        String snapshot = ActivityLog.snapshot();
        TestExpectations.require(snapshot.startsWith("Evicted events: 1\n"), "Eviction is visible");
        TestExpectations.require(snapshot.contains("session=" + token.id), "Session identity exported");
        String event = snapshot.split("\n")[1];
        java.time.OffsetDateTime.parse(event.substring(0, event.indexOf(' ')));
        TestExpectations.equal(501, snapshot.split("\n").length, "Five hundred events retained");
        ActivityLog.clear();
        token.cancel();
    }

    public static void immutableConfigAndUnknownMode() {
        Set<String> apps = new HashSet<>();
        apps.add("synthetic.one");
        Map<String, Object> values = new HashMap<>();
        values.put("mode", "full"); values.put("apps", apps);
        VpnConfiguration config = new VpnConfiguration(values);
        apps.clear(); values.put("mode", "dns");
        TestExpectations.require(config.mode == VpnMode.FULL && config.apps.size() == 1, "Active snapshot does not follow later edits");
        values.put("mode", "unknown");
        boolean rejected = false;
        try { new VpnConfiguration(values); } catch (IllegalArgumentException expected) { rejected = true; }
        TestExpectations.require(rejected, "Unknown mode rejected rather than starting another mode");
    }

    public static void independentCleanup() throws Exception {
        CleanupFailures cleanup = new CleanupFailures();
        AtomicLong closed = new AtomicLong();
        cleanup.attempt(() -> { throw new IOException("Synthetic close failure"); });
        cleanup.attempt(closed::incrementAndGet);
        cleanup.attempt(closed::incrementAndGet);
        boolean reported = false;
        try { cleanup.throwIfAny(); } catch (IOException expected) { reported = true; }
        TestExpectations.require(reported, "Cleanup failure retained");
        TestExpectations.equal(2, closed.get(), "Other resources still cleaned");
    }

    public static void staleServiceStatusRejected() {
        SessionLifecycle first = new SessionLifecycle(Runnable::run, VpnRuntimeStatus::publish);
        SessionLifecycle second = new SessionLifecycle(Runnable::run, VpnRuntimeStatus::publish);
        long owner = second.snapshot().ownerId;
        first.stop("Late old service stop");
        TestExpectations.equal(owner, VpnRuntimeStatus.snapshot().ownerId, "Old service cannot overwrite current UI authority");
    }
}
