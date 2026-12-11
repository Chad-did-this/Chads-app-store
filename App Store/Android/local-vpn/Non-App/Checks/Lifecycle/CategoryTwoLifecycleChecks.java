package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class CategoryTwoLifecycleChecks {

    private CategoryTwoLifecycleChecks() {}

    static final class ControlledWorker implements Executor {

        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        boolean rejectTasks;

        public void execute(Runnable operation) {
            if (rejectTasks) {
                throw new RejectedExecutionException("Controlled rejection");
            }
            tasks.add(operation);
        }

        void drain() {
            while (!tasks.isEmpty()) {
                tasks.remove().run();
            }
        }
    }

    static class ControlledSession implements ManagedVpnSession {

        int closeCount;
        boolean failStart;
        boolean failClose;

        public void startSessionEngine() throws IOException {
            if (failStart) {
                throw new IOException("Controlled engine failure");
            }
        }

        public boolean isSessionEngineHealthy() { return true; }

        public void updateSessionTrafficStatistics() {}

        public void close() throws IOException {
            closeCount++;
            if (failClose) {
                throw new IOException("Controlled cleanup failure");
            }
        }
    }

    public static void queuedStartClaimsOwnership() {
        ControlledWorker worker = new ControlledWorker();
        VpnSessionLifecycleManager first = new VpnSessionLifecycleManager(worker, ignored -> {});
        VpnSessionLifecycleManager second = new VpnSessionLifecycleManager(worker, ignored -> {});
        try {
            TestExpectations.require(first.requestVpnSessionStart("first", token -> new ControlledSession()), "First request accepted");
            TestExpectations.require(!second.requestVpnSessionStart("second", token -> new ControlledSession()),
                "Queued startup already reserves process resources");
        } finally {
            first.requestVpnSessionStop("Test cleanup");
            second.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }
    }

    public static void rejectedStartReleasesReservation() {
        ControlledWorker worker = new ControlledWorker();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        worker.rejectTasks = true;
        try {
            TestExpectations.require(!manager.requestVpnSessionStart("rejected", token -> new ControlledSession()),
                "Rejected startup is declined without throwing");
            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED,
                "Scheduling failure is terminal instead of stuck starting");
            TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Unstarted reservation released");
        } finally {
            worker.rejectTasks = false;
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }
    }

    public static void rejectedCleanupRetainsOwnership() {
        ControlledWorker worker = new ControlledWorker();
        ControlledSession session = new ControlledSession();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("session", token -> session);
        worker.drain();
        worker.rejectTasks = true;
        try {
            manager.requestVpnSessionStop("User stop");
            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED,
                "Rejected cleanup leaves a retryable failure");
            TestExpectations.require(!manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
                "Scheduling rejection is not release evidence");
            TestExpectations.require(!VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Old owner retained");
        } finally {
            worker.rejectTasks = false;
            manager.requestVpnSessionStop("Retry cleanup");
            worker.drain();
        }
        TestExpectations.equal(1, session.closeCount, "Only accepted cleanup executes");
        TestExpectations.require(manager.getCurrentLifecycleStatus().areSessionResourcesReleased, "Retry releases resources");
    }

    public static void rejectedHealthCheckCanRecover() {
        ControlledWorker worker = new ControlledWorker();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("session", token -> new ControlledSession());
        worker.drain();
        worker.rejectTasks = true;
        try {
            manager.scheduleSessionHealthCheck();
            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED,
                "Rejected monitoring cancels unsafe session and retains cleanup failure");
        } finally {
            worker.rejectTasks = false;
            manager.requestVpnSessionStop("Retry cleanup");
            worker.drain();
        }
        manager.requestVpnSessionStart("replacement", token -> new ControlledSession());
        worker.drain();
        try {
            manager.scheduleSessionHealthCheck();
            TestExpectations.equal(1, worker.tasks.size(), "Health queue flag resets after rejected task");
        } finally {
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }
    }

    public static void primaryFailureSurvivesCleanupFailure() {
        ControlledWorker worker = new ControlledWorker();
        ControlledSession session = new ControlledSession();
        session.failStart = true;
        session.failClose = true;
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("session", token -> session);
        worker.drain();
        try {
            String failure = manager.getCurrentLifecycleStatus().statusMessage;
            TestExpectations.require(failure.contains("Startup failed") && failure.contains("Cleanup incomplete"),
                "Primary and cleanup failures are both visible");
            new VpnSessionLifecycleManager(worker, ignored -> {});
            TestExpectations.require(!VpnRuntimeStatus.getCurrentRuntimeStatus().areSessionResourcesReleased,
                "A newer manager cannot hide the retained resource owner");
        } finally {
            session.failClose = false;
            manager.requestVpnSessionStop("Retry cleanup");
            worker.drain();
        }
        TestExpectations.require(manager.getCurrentLifecycleStatus().statusMessage.contains("Startup failed"),
            "Recovery preserves original failure");
    }

    public static void concurrentLeaseCloseIsExclusive() throws Exception {
        SessionResourceRegistry registry = new SessionResourceRegistry();
        AtomicInteger releaseCount = new AtomicInteger();
        CountDownLatch firstReleaseEntered = new CountDownLatch(1);
        CountDownLatch permitRelease = new CountDownLatch(1);
        SessionResourceRegistry.OwnedResourceLease<Closeable> lease = registry.registerOwnedSessionResource(() -> {
            releaseCount.incrementAndGet();
            firstReleaseEntered.countDown();
            try {
                if (!permitRelease.await(2, TimeUnit.SECONDS)) {
                    throw new IOException("Release barrier expired");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            }
        });
        CompletableFuture<Void> workerRelease = CompletableFuture.runAsync(() -> closeLease(lease));
        TestExpectations.require(firstReleaseEntered.await(1, TimeUnit.SECONDS), "First release entered");
        CompletableFuture<Void> cleanupRelease = CompletableFuture.runAsync(() -> closeLease(lease));
        permitRelease.countDown();
        workerRelease.get(2, TimeUnit.SECONDS);
        cleanupRelease.get(2, TimeUnit.SECONDS);
        registry.close();
        TestExpectations.equal(1, releaseCount.get(), "Concurrent and repeated cleanup release resource once");
        TestExpectations.equal(0, registry.getRetainedResourceCount(), "Successful release removes lease");
    }

    private static void closeLease(Closeable lease) {
        try {
            lease.close();
        } catch (IOException failure) {
            throw new RuntimeException(failure);
        }
    }

    public static void repeatedCyclesReleaseOwners() {
        ControlledWorker worker = new ControlledWorker();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        for (int cycle = 0; cycle < 100; cycle++) {
            ControlledSession session = new ControlledSession();
            TestExpectations.require(manager.requestVpnSessionStart("cycle", token -> session), "Cycle starts");
            worker.drain();
            manager.requestVpnSessionStop("Cycle ends");
            manager.requestVpnSessionStop("Duplicate stop");
            worker.drain();
            TestExpectations.equal(1, session.closeCount, "Cycle cleaned once");
            TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Cycle releases process owner");
        }
    }
}
