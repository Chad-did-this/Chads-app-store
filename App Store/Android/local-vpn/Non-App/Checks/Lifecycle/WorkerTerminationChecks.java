package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class WorkerTerminationChecks {
    private WorkerTerminationChecks() {}

    public static void uncooperativePool() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            pool.execute(() -> {
                entered.countDown();
                boolean waiting = true;
                while (waiting) {
                    try { release.await(); waiting = false; }
                    catch (InterruptedException expected) {}
                }
            });
            TestExpectations.require(entered.await(2, TimeUnit.SECONDS), "Controlled worker started");
            boolean rejected = false;
            try { WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(pool, 25); }
            catch (IOException unconfirmed) { rejected = true; }
            TestExpectations.require(rejected, "Shutdown request alone cannot confirm termination");
            TestExpectations.require(!pool.isTerminated(), "Fixture still owns live worker");
            release.countDown();
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(pool, 2000);
            TestExpectations.require(pool.isTerminated(), "Retry confirms actual exit");
        } finally {
            release.countDown();
            pool.shutdownNow();
            TestExpectations.require(pool.awaitTermination(2, TimeUnit.SECONDS), "Fixture reclaimed");
        }
    }

    public static void uncooperativeThread() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        Thread thread = new Thread(() -> {
            try { release.await(); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        }, "controlled-retired-reader");
        thread.start();
        try {
            boolean rejected = false;
            try { WorkerShutdownManager.awaitWorkerThreadTermination(thread, 25); }
            catch (IOException unconfirmed) { rejected = true; }
            TestExpectations.require(rejected, "Live reader cannot be declared closed");
            release.countDown();
            WorkerShutdownManager.awaitWorkerThreadTermination(thread, 2000);
        } finally {
            release.countDown();
            thread.interrupt();
            thread.join(2000);
            TestExpectations.require(!thread.isAlive(), "Fixture reader reclaimed");
        }
    }
}
