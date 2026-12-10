package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleStatusSnapshot;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class LifecycleChecks {
    private LifecycleChecks() {}

    private static final class Queue implements Executor {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        public void execute(Runnable task) { tasks.add(task); }
        void drain() { while (!tasks.isEmpty()) tasks.remove().run(); }
    }

    private static class Backend implements ManagedVpnSession {
        int starts;
        int closes;
        boolean failStart;
        boolean failCloseOnce;
        public void startSessionEngine() throws Exception {
            starts++;
            if (failStart) throw new IOException("Synthetic startup failure");
        }
        public boolean isSessionEngineHealthy() { return true; }
        public void updateSessionTrafficStatistics() {}
        public void close() throws Exception {
            closes++;
            if (failCloseOnce) { failCloseOnce = false; throw new IOException("Synthetic close failure"); }
        }
    }

    public static void duplicateAndCanceledStart() {
        Queue queue = new Queue();
        Backend backend = new Backend();
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(queue, ignored -> {});
        TestExpectations.require(owner.requestVpnSessionStart("test", token -> backend), "Initial start accepted");
        TestExpectations.require(!owner.requestVpnSessionStart("duplicate", token -> backend), "Duplicate start rejected");
        owner.requestVpnSessionStop("Canceled before startup");
        queue.drain();
        TestExpectations.equal(0, backend.starts, "Canceled queued start does not acquire backend");
        TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.STOPPED, "Canceled start stopped");
        TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Lease released after cancellation");
    }

    public static void startupRollbackAndFailureRetention() {
        Queue queue = new Queue();
        Backend backend = new Backend();
        backend.failStart = true;
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(queue, ignored -> {});
        owner.requestVpnSessionStart("test", token -> backend);
        queue.drain();
        TestExpectations.equal(1, backend.closes, "Failed startup rolls back exactly once");
        TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED, "Failure survives cleanup");
        TestExpectations.require(owner.getCurrentLifecycleStatus().areSessionResourcesReleased, "Failed-start resources released");
        TestExpectations.require(owner.getCurrentLifecycleStatus().sessionGenerationId > 0, "Terminal state keeps generation identity");
        owner.handleServiceDestruction();
        queue.drain();
        TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED, "Service destruction cannot erase startup failure");
    }

    public static void cleanupResidueBlocksRestart() {
        Queue queue = new Queue();
        Backend backend = new Backend();
        backend.failCloseOnce = true;
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(queue, ignored -> {});
        owner.requestVpnSessionStart("test", token -> backend);
        queue.drain();
        owner.requestVpnSessionStop("User stop");
        queue.drain();
        TestExpectations.require(!owner.getCurrentLifecycleStatus().areSessionResourcesReleased, "Cleanup residue stays visible");
        TestExpectations.require(!owner.requestVpnSessionStart("unsafe", token -> new Backend()), "Restart blocked by residue");
        owner.requestVpnSessionStop("Retry owned cleanup");
        queue.drain();
        TestExpectations.equal(2, backend.closes, "Explicit cleanup retry occurs once");
        TestExpectations.require(owner.getCurrentLifecycleStatus().areSessionResourcesReleased, "Successful retry releases resources");
    }

    public static void staleCompletionCannotFailNewSession() {
        Queue queue = new Queue();
        VpnSessionCancellationToken[] tokens = new VpnSessionCancellationToken[2];
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(queue, ignored -> {});
        owner.requestVpnSessionStart("first", token -> { tokens[0] = token; return new Backend(); });
        queue.drain();
        owner.requestVpnSessionStop("Stop first");
        queue.drain();
        owner.requestVpnSessionStart("second", token -> { tokens[1] = token; return new Backend(); });
        queue.drain();
        owner.reportSessionFailureAndRequestShutdown(tokens[0], "Late old reader failure");
        queue.drain();
        TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.RUNNING_UNVERIFIED, "New session survives old failure");
        TestExpectations.equal(tokens[1].sessionGenerationId, owner.getCurrentLifecycleStatus().sessionGenerationId, "Current generation unchanged");
        owner.requestVpnSessionStop("Cleanup");
        queue.drain();
    }

    public static void revokeDuringBlockedStartup() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<VpnLifecycleStatusSnapshot> observations = java.util.Collections.synchronizedList(new ArrayList<>());
        VpnSessionCancellationToken[] token = new VpnSessionCancellationToken[1];
        Backend backend = new Backend() {
            public void startSessionEngine() throws Exception {
                entered.countDown();
                if (!release.await(3, TimeUnit.SECONDS)) throw new IOException("Test barrier expired");
            }
        };
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(worker, observations::add);
        try {
            owner.requestVpnSessionStart("test", current -> { token[0] = current; return backend; });
            TestExpectations.require(entered.await(2, TimeUnit.SECONDS), "Startup reached barrier");
            owner.requestVpnSessionStop("Permission revoked");
            TestExpectations.require(!token[0].isActive(), "Revoke invalidates generation immediately");
            TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.STOPPING, "Stop visible before startup returns");
            release.countDown();
            worker.submit(() -> {}).get(3, TimeUnit.SECONDS);
            TestExpectations.equal(1, backend.closes, "Canceled startup cleaned once");
            TestExpectations.require(observations.stream().noneMatch(s -> s.lifecycleState == VpnLifecycleState.RUNNING_UNVERIFIED),
                "Canceled completion never publishes running");
        } finally {
            release.countDown();
            owner.requestVpnSessionStop("Test cleanup");
            worker.shutdown();
            TestExpectations.require(worker.awaitTermination(3, TimeUnit.SECONDS), "Test worker terminates");
        }
    }

    public static void processResourceLease() {
        Queue queue = new Queue();
        VpnSessionLifecycleManager first = new VpnSessionLifecycleManager(queue, ignored -> {});
        VpnSessionLifecycleManager second = new VpnSessionLifecycleManager(queue, ignored -> {});
        first.requestVpnSessionStart("first", token -> new Backend());
        queue.drain();
        TestExpectations.require(!second.requestVpnSessionStart("overlap", token -> new Backend()), "Two service owners cannot hold TUN/native resources");
        first.requestVpnSessionStop("Release first");
        queue.drain();
        TestExpectations.require(second.requestVpnSessionStart("second", token -> new Backend()), "New owner can start after confirmed release");
        queue.drain();
        second.requestVpnSessionStop("Cleanup");
        queue.drain();
    }

    public static void healthFailureAndBoundedPoll() {
        Queue queue = new Queue();
        Backend backend = new Backend() { public boolean isSessionEngineHealthy() { return false; } };
        VpnSessionLifecycleManager owner = new VpnSessionLifecycleManager(queue, ignored -> {});
        owner.requestVpnSessionStart("test", token -> backend);
        queue.drain();
        for (int index = 0; index < 1000; index++) owner.scheduleSessionHealthCheck();
        TestExpectations.equal(1, queue.tasks.size(), "One queued health operation at most");
        queue.drain();
        TestExpectations.require(owner.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED, "Engine failure retained");
        TestExpectations.equal(1, backend.closes, "Health failure cleans current backend once");
    }
}
