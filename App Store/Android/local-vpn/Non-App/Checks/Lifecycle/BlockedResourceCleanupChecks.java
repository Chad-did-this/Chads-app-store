package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;

public final class BlockedResourceCleanupChecks {

    private BlockedResourceCleanupChecks() {}

    public static void blockedCloseDoesNotPreventIndependentRelease() throws Exception {

        SessionResourceRegistry resources = new SessionResourceRegistry();
        CountDownLatch blockedCloseEntered = new CountDownLatch(1);
        CountDownLatch permitBlockedClose = new CountDownLatch(1);
        CountDownLatch independentResourceReleased = new CountDownLatch(1);
        AtomicInteger blockedCloseCount = new AtomicInteger();

        resources.registerOwnedSessionResource((Closeable) () -> {
            blockedCloseCount.incrementAndGet();
            blockedCloseEntered.countDown();
            try {
                TestExpectations.require(permitBlockedClose.await(4, TimeUnit.SECONDS), "Blocked resource released by fixture");
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                throw new IOException(interruption);
            }
        });
        resources.registerOwnedSessionResource((Closeable) independentResourceReleased::countDown);

        CompletableFuture<Void> cleanup = CompletableFuture.runAsync(() -> {
            try {
                resources.close();
            } catch (IOException failure) {
                throw new IllegalStateException(failure);
            }
        });

        try {
            TestExpectations.require(blockedCloseEntered.await(1, TimeUnit.SECONDS), "First resource is deliberately blocked");
            TestExpectations.require(independentResourceReleased.await(1, TimeUnit.SECONDS),
                "Independent resource must close before the blocked resource returns");
            TestExpectations.require(resources.getRetainedResourceCount() > 0, "Blocked resource remains owned");
        } finally {
            permitBlockedClose.countDown();
            cleanup.get(3, TimeUnit.SECONDS);
            resources.close();
        }

        TestExpectations.equal(1, blockedCloseCount.get(), "Underlying resource released once");
        TestExpectations.equal(0, resources.getRetainedResourceCount(), "Completed cleanup releases all resources");
    }

    public static void pendingReleaseIsObservedWithoutDuplicateClose() throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker releaseWorker = new CategoryTwoLifecycleChecks.ControlledWorker();
        SessionResourceRegistry resources = new SessionResourceRegistry(releaseWorker, 20);
        AtomicInteger closes = new AtomicInteger();
        resources.registerOwnedSessionResource((Closeable) closes::incrementAndGet);

        expectIncompleteRelease(resources);
        expectIncompleteRelease(resources);
        TestExpectations.equal(1, releaseWorker.tasks.size(), "Retries observe the same pending release");
        TestExpectations.equal(1, resources.getRetainedResourceCount(), "Timeout retains owner");

        releaseWorker.drain();
        resources.close();
        TestExpectations.equal(1, closes.get(), "Successful release is not invoked again");
    }

    public static void rejectedReleaseRetainsAndCanRetry() throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker releaseWorker = new CategoryTwoLifecycleChecks.ControlledWorker();
        SessionResourceRegistry resources = new SessionResourceRegistry(releaseWorker, 20);
        AtomicInteger closes = new AtomicInteger();
        resources.registerOwnedSessionResource((Closeable) closes::incrementAndGet);
        releaseWorker.rejectTasks = true;
        expectIncompleteRelease(resources);
        TestExpectations.equal(1, resources.getRetainedResourceCount(), "Scheduling rejection retains resource");
        TestExpectations.equal(0, closes.get(), "Rejected work did not release resource");

        releaseWorker.rejectTasks = false;
        CompletableFuture<Void> recovery = resources.requestResourceCleanup();
        releaseWorker.drain();
        recovery.get(1, TimeUnit.SECONDS);
        TestExpectations.equal(1, closes.get(), "Accepted retry releases resource once");
        TestExpectations.equal(0, resources.getRetainedResourceCount(), "Confirmed retry releases ownership");
    }

    public static void nestedRegistriesDoNotConsumeWaitingWorkers() throws Exception {

        SessionResourceRegistry parent = new SessionResourceRegistry();
        AtomicInteger closes = new AtomicInteger();

        for (int child = 0; child < 20; child++) {
            SessionResourceRegistry nested = new SessionResourceRegistry();
            nested.registerOwnedSessionResource((Closeable) closes::incrementAndGet);
            parent.registerOwnedSessionResource(nested);
        }

        parent.close();
        TestExpectations.equal(20, closes.get(), "More nested owners than release workers still finish");
        TestExpectations.equal(0, parent.getRetainedResourceCount(), "Nested owners release after their children");
    }

    public static void allIndependentFailuresAreRetained() throws Exception {

        SessionResourceRegistry resources = new SessionResourceRegistry();
        AtomicInteger attempts = new AtomicInteger();
        resources.registerOwnedSessionResource((Closeable) () -> {
            attempts.incrementAndGet();
            throw new IOException("First controlled failure");
        });
        resources.registerOwnedSessionResource((Closeable) () -> {
            attempts.incrementAndGet();
            throw new IOException("Second controlled failure");
        });

        try {
            resources.requestResourceCleanup().join();
            throw new AssertionError("Both resources deliberately fail");
        } catch (CompletionException expected) {
            TestExpectations.equal(2, expected.getCause().getSuppressed().length, "Both independent failures remain observable");
        }

        TestExpectations.equal(2, attempts.get(), "Both closes were attempted");
        TestExpectations.equal(2, resources.getRetainedResourceCount(), "Both failed owners retained");
    }

    public static void interruptedWaitDoesNotDiscardOwnership() throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker releaseWorker = new CategoryTwoLifecycleChecks.ControlledWorker();
        SessionResourceRegistry resources = new SessionResourceRegistry(releaseWorker, 20);
        resources.registerOwnedSessionResource((Closeable) () -> {});

        try {
            Thread.currentThread().interrupt();
            expectIncompleteRelease(resources);
            TestExpectations.require(Thread.currentThread().isInterrupted(), "Interrupt status restored");
            TestExpectations.equal(1, resources.getRetainedResourceCount(), "Interrupted observation retains resource");
        } finally {
            Thread.interrupted();
            releaseWorker.drain();
            resources.close();
        }
    }

    public static void saturatedReleaseWorkerNeverDropsOwnership() throws Exception {

        ThreadPoolExecutor releaseWorker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1));
        SessionResourceRegistry resources = new SessionResourceRegistry(releaseWorker, 1000);
        CountDownLatch releaseEntered = new CountDownLatch(1);
        CountDownLatch permitRelease = new CountDownLatch(1);
        AtomicInteger completedReleases = new AtomicInteger();
        resources.registerOwnedSessionResource((Closeable) () -> {
            releaseEntered.countDown();
            try {
                TestExpectations.require(permitRelease.await(3, TimeUnit.SECONDS), "Saturation barrier released");
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                throw new IOException(interruption);
            }
            completedReleases.incrementAndGet();
        });
        resources.registerOwnedSessionResource((Closeable) completedReleases::incrementAndGet);
        resources.registerOwnedSessionResource((Closeable) completedReleases::incrementAndGet);
        CompletableFuture<Void> firstAttempt = resources.requestResourceCleanup();

        try {
            TestExpectations.require(releaseEntered.await(1, TimeUnit.SECONDS), "Single worker blocked");
            TestExpectations.equal(1, releaseWorker.getQueue().size(), "Queue remains bounded");
            TestExpectations.equal(1, releaseWorker.getLargestPoolSize(), "Worker count remains bounded");
            permitRelease.countDown();

            try {
                firstAttempt.join();
                throw new AssertionError("Third submission must have been rejected");
            } catch (CompletionException expected) {
                TestExpectations.equal(1, resources.getRetainedResourceCount(), "Rejected third owner retained");
            }

            resources.close();
            TestExpectations.equal(3, completedReleases.get(), "Retry reclaims all resources without duplicates");
        } finally {
            permitRelease.countDown();
            releaseWorker.shutdown();
            TestExpectations.require(releaseWorker.awaitTermination(2, TimeUnit.SECONDS), "Saturation fixture terminates");
        }
    }

    public static void failedLateReleaseRemainsRecoverable() throws Exception {

        SessionResourceRegistry resources = new SessionResourceRegistry();
        AtomicInteger attempts = new AtomicInteger();
        resources.close();

        try {
            resources.registerOwnedSessionResource((Closeable) () -> {
                if (attempts.incrementAndGet() == 1) {
                    throw new IOException("Controlled late resource failure");
                }
            });
            throw new AssertionError("Closed owner must reject late registration");
        } catch (IOException expected) {
            TestExpectations.equal(1, resources.getRetainedResourceCount(), "Late failed release retains its lease");
        }

        resources.close();
        TestExpectations.equal(2, attempts.get(), "Completed failed release safely retried once");
        TestExpectations.equal(0, resources.getRetainedResourceCount(), "Recovered late resource removed");
    }

    public static void incompleteLeaseStopsFurtherAcquisition() throws Exception {

        CategoryTwoLifecycleChecks.ControlledWorker releaseWorker = new CategoryTwoLifecycleChecks.ControlledWorker();
        SessionResourceRegistry resources = new SessionResourceRegistry(releaseWorker, 20);
        SessionResourceRegistry.OwnedResourceLease<Closeable> resource = resources.registerOwnedSessionResource(() -> {});
        AtomicInteger acquisitions = new AtomicInteger();

        try {
            resource.close();
            throw new AssertionError("Queued close must remain pending");
        } catch (IOException expected) {
            TestExpectations.require(!resources.isAcceptingResourceAcquisitions(), "Unconfirmed release stops acquisition growth");
        }

        try {
            resources.acquireOwnedSessionResource(() -> {
                acquisitions.incrementAndGet();
                return (Closeable) () -> {};
            });
            throw new AssertionError("Unsafe acquisition must be rejected");
        } catch (IOException expected) {
            TestExpectations.equal(0, acquisitions.get(), "No new resource created after retained release failure");
        }

        releaseWorker.drain();
        resources.close();
    }

    private static void expectIncompleteRelease(SessionResourceRegistry resources) throws Exception {

        try {
            resources.close();
            throw new AssertionError("Pending or failed release must not appear successful");
        } catch (IOException expected) {
            TestExpectations.require(resources.getRetainedResourceCount() > 0, "Unconfirmed resource remains owned");
        }
    }
}
