package com.chads.localvpn.core.concurrency;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public final class WorkerShutdownManager {

    private WorkerShutdownManager() {}

    public static void awaitWorkerThreadTermination(Thread workerThread, long shutdownTimeoutMilliseconds) throws IOException {

        if (shutdownTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive termination budget required");
        }
        try {

            workerThread.join(shutdownTimeoutMilliseconds);

        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while awaiting worker termination", interrupted);
        }
        if (workerThread.isAlive()) {
            throw new IOException("Worker termination unconfirmed: " + workerThread.getName());
        }
    }

    public static void shutdownAndAwaitWorkerExecutorTermination(ExecutorService workerExecutor,
        long shutdownTimeoutMilliseconds) throws IOException {

        if (shutdownTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive termination budget required");
        }
        workerExecutor.shutdownNow();
        try {
            if (!workerExecutor.awaitTermination(shutdownTimeoutMilliseconds, TimeUnit.MILLISECONDS)) {
                throw new IOException("Worker pool termination unconfirmed");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while awaiting worker pool termination", interrupted);
        }
    }
}
