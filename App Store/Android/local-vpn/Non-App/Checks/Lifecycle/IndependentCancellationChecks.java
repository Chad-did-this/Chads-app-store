package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class IndependentCancellationChecks {

    private IndependentCancellationChecks() {}

    public static void stopCancelsNetworkingWhileStartupIsBlocked() throws Exception {

        ExecutorService lifecycleWorker = Executors.newSingleThreadExecutor();
        CountDownLatch startupEntered = new CountDownLatch(1);
        CountDownLatch networkCanceled = new CountDownLatch(1);
        CountDownLatch resourcesReleased = new CountDownLatch(1);
        AtomicInteger closeCount = new AtomicInteger();
        ManagedVpnSession session = new ManagedVpnSession() {

            public void startSessionEngine() throws InterruptedException {
                startupEntered.countDown();
                TestExpectations.require(networkCanceled.await(3, TimeUnit.SECONDS), "Independent cancellation unblocks startup");
            }

            public void cancelSessionNetworkOperations() {
                networkCanceled.countDown();
            }

            public boolean isSessionEngineHealthy() { return true; }

            public void updateSessionTrafficStatistics() {}

            public void close() { closeCount.incrementAndGet(); }
        };

        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(lifecycleWorker, status -> {
            if (status.sessionGenerationId > 0 && status.areSessionResourcesReleased) {
                resourcesReleased.countDown();
            }
        });

        try {
            manager.requestVpnSessionStart("blocked network startup", token -> session);
            TestExpectations.require(startupEntered.await(1, TimeUnit.SECONDS), "Startup reached blocked operation");
            manager.requestVpnSessionStop("User stop");
            TestExpectations.require(resourcesReleased.await(2, TimeUnit.SECONDS), "Stop unblocks networking and finishes cleanup");
            TestExpectations.equal(1, closeCount.get(), "Backend cleanup occurs once after canceled startup returns");
        } finally {
            networkCanceled.countDown();
            manager.requestVpnSessionStop("Test cleanup");
            lifecycleWorker.shutdown();
            TestExpectations.require(lifecycleWorker.awaitTermination(2, TimeUnit.SECONDS), "Lifecycle fixture terminates");
        }
    }

    public static void pendingCancellationWorkerRetainsSessionOwnership() throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        CountDownLatch cancellationEntered = new CountDownLatch(1);
        CountDownLatch allowCancellationReturn = new CountDownLatch(1);
        CategoryTwoLifecycleChecks.ControlledSession session = new CategoryTwoLifecycleChecks.ControlledSession() {

            public void cancelSessionNetworkOperations() throws InterruptedException {
                cancellationEntered.countDown();
                TestExpectations.require(allowCancellationReturn.await(5, TimeUnit.SECONDS), "Cancellation barrier released");
            }
        };

        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("blocked cancellation", token -> session);
        worker.drain();
        manager.requestVpnSessionStop("Stop");

        try {
            TestExpectations.require(cancellationEntered.await(1, TimeUnit.SECONDS), "Cancellation runs independently");
            worker.drain();
            TestExpectations.require(!manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
                "Backend close alone cannot release an outstanding cancellation worker");
            TestExpectations.require(!VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Worker retains process ownership");
        } finally {
            allowCancellationReturn.countDown();
            manager.requestVpnSessionStop("Recover completed cancellation");
            worker.drain();
        }

        TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Confirmed cancellation completion permits release");
    }

    public static void failedCancellationStillAttemptsBackendCleanup() {

        VpnActivityLog.clearActivityLog();
        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        CategoryTwoLifecycleChecks.ControlledSession session = new CategoryTwoLifecycleChecks.ControlledSession() {

            public void cancelSessionNetworkOperations() throws IOException {
                throw new IOException("Controlled socket cancellation failure");
            }
        };

        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("failed cancellation", token -> session);
        worker.drain();
        manager.requestVpnSessionStop("Stop");
        worker.drain();

        TestExpectations.equal(1, session.closeCount, "Failed early cancellation does not skip backend cleanup");
        TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Confirmed backend close releases resources");
        TestExpectations.require(VpnActivityLog.getActivityLogText().contains("Network cancellation failed: IOException"),
            "Failed independent cancellation is recorded without private exception text");
    }
}
