package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleOperationWatchdog;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class LifecycleDeadlineChecks {

    private LifecycleDeadlineChecks() {}

    private static final class ControlledDeadlines implements VpnLifecycleOperationWatchdog.DeadlineScheduler {

        final List<Runnable> deadlineCallbacks = new ArrayList<>();
        boolean rejectScheduling;

        public Runnable scheduleDeadline(Runnable deadlineCallback, long timeoutMilliseconds) {

            if (rejectScheduling) {
                throw new RejectedExecutionException("Controlled watchdog rejection");
            }

            deadlineCallbacks.add(deadlineCallback);
            return () -> {};
        }

        void expireLatestOperation() {

            deadlineCallbacks.get(deadlineCallbacks.size() - 1).run();
        }
    }

    private static final class BlockedOperationSession implements ManagedVpnSession {

        final CountDownLatch operationEntered = new CountDownLatch(1);
        final CountDownLatch permitCompletion = new CountDownLatch(1);
        final AtomicInteger closeCount = new AtomicInteger();
        final String blockedOperation;

        BlockedOperationSession(String blockedOperation) {

            this.blockedOperation = blockedOperation;
        }

        private void blockSelectedOperation(String operation) {

            if (!blockedOperation.equals(operation)) {
                return;
            }

            operationEntered.countDown();

            try {
                TestExpectations.require(permitCompletion.await(3, TimeUnit.SECONDS), "Controlled operation released");
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interruption);
            }
        }

        public void startSessionEngine() {

            blockSelectedOperation("Startup");
        }

        public boolean isSessionEngineHealthy() {

            blockSelectedOperation("Health check");
            return true;
        }

        public void updateSessionTrafficStatistics() {}

        public void close() throws IOException {

            closeCount.incrementAndGet();
            blockSelectedOperation("Cleanup");
        }
    }

    public static void stalledStartupCancelsAndRetainsOwnership() throws Exception {

        exerciseBlockedOperation("Startup");
    }

    public static void stalledHealthCheckCancelsAndRetainsOwnership() throws Exception {

        exerciseBlockedOperation("Health check");
    }

    public static void overallCleanupDeadlineDoesNotDuplicateClose() throws Exception {

        exerciseBlockedOperation("Cleanup");
    }

    private static void exerciseBlockedOperation(String blockedOperation) throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        ControlledDeadlines deadlines = new ControlledDeadlines();
        BlockedOperationSession session = new BlockedOperationSession(blockedOperation);
        AtomicReference<VpnSessionCancellationToken> token = new AtomicReference<>();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {},
            new VpnLifecycleOperationWatchdog(deadlines, 100));

        manager.requestVpnSessionStart("deadline fixture", sessionToken -> {
            token.set(sessionToken);
            return session;
        });

        if (!blockedOperation.equals("Startup")) {
            worker.drain();

            if (blockedOperation.equals("Cleanup")) {
                manager.requestVpnSessionStop("User stop");
            } else {
                manager.scheduleSessionHealthCheck();
            }
        }

        CompletableFuture<Void> blockedWorker = CompletableFuture.runAsync(worker::drain);

        try {
            TestExpectations.require(session.operationEntered.await(1, TimeUnit.SECONDS), "Operation reached barrier");
            deadlines.expireLatestOperation();
            TestExpectations.require(!token.get().isActive(), "Watchdog cancels independently of blocked worker");

            if (!blockedOperation.equals("Cleanup")) {
                TestExpectations.require(manager.getCurrentLifecycleStatus().statusMessage.contains(blockedOperation + " deadline"),
                    "Overdue operation identifies original failure");
                deadlines.expireLatestOperation();
            }

            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.FAILED,
                "Overall cleanup deadline publishes failure independently");
            TestExpectations.require(!manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
                "Deadline is not release confirmation");
            TestExpectations.require(!VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Overdue operation retains owner");
            TestExpectations.require(!manager.requestVpnSessionStart("unsafe replacement", ignored -> session),
                "No restart during outstanding operation");

            for (int duplicateStop = 0; duplicateStop < 100; duplicateStop++) {
                manager.requestVpnSessionStop("Duplicate stop");
            }

            TestExpectations.equal(blockedOperation.equals("Cleanup") ? 0 : 1, worker.tasks.size(),
                "One cleanup attempt despite repeated Stop after timeout");
        } finally {
            session.permitCompletion.countDown();
            blockedWorker.get(2, TimeUnit.SECONDS);
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }

        TestExpectations.equal(1, session.closeCount.get(), "Original queued cleanup executes once");
        TestExpectations.require(manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
            "Only completed cleanup releases ownership");
        TestExpectations.require(manager.getCurrentLifecycleStatus().statusMessage.contains("cleanup recovered"),
            "Late completion reports recovery and preserves failure");
    }

    public static void staleDeadlinesCannotCancelReplacement() {

        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        ControlledDeadlines deadlines = new ControlledDeadlines();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {},
            new VpnLifecycleOperationWatchdog(deadlines, 100));

        manager.requestVpnSessionStart("old", token -> new CategoryTwoLifecycleChecks.ControlledSession());
        worker.drain();
        manager.requestVpnSessionStop("Old stop");
        worker.drain();
        List<Runnable> oldCallbacks = new ArrayList<>(deadlines.deadlineCallbacks);
        AtomicReference<VpnSessionCancellationToken> currentToken = new AtomicReference<>();

        manager.requestVpnSessionStart("new", token -> {
            currentToken.set(token);
            return new CategoryTwoLifecycleChecks.ControlledSession();
        });
        worker.drain();

        try {
            oldCallbacks.forEach(Runnable::run);
            deadlines.expireLatestOperation();
            TestExpectations.require(currentToken.get().isActive(), "Canceled and retired deadlines have no effect");
            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.RUNNING_UNVERIFIED,
                "Completed startup deadline cannot cancel running session");
        } finally {
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }
    }

    public static void rejectedWatchdogNeverCertifiesCleanup() {

        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        ControlledDeadlines deadlines = new ControlledDeadlines();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {},
            new VpnLifecycleOperationWatchdog(deadlines, 100));
        manager.requestVpnSessionStart("fixture", token -> new CategoryTwoLifecycleChecks.ControlledSession());
        worker.drain();
        deadlines.rejectScheduling = true;

        try {
            manager.requestVpnSessionStop("Stop with unavailable watchdog");
            TestExpectations.require(!manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
                "Rejected deadline scheduling retains backend");
        } finally {
            deadlines.rejectScheduling = false;
            manager.requestVpnSessionStop("Recovery");
            worker.drain();
        }

        TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Safe retry remains possible");
    }
}
