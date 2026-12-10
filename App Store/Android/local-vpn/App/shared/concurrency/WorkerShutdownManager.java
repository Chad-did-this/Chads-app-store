package com.chads.localvpn.core.concurrency;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public final class WorkerShutdownManager {
    private WorkerShutdownManager() {}

    public static void await(Thread thread, long budgetMillis) throws IOException {
        if (budgetMillis <= 0) {
            throw new IllegalArgumentException("Positive termination budget required");
        }
        try { thread.join(budgetMillis); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while awaiting worker termination", interrupted);
        }
        if (thread.isAlive()) {
            throw new IOException("Worker termination unconfirmed: " + thread.getName());
        }
    }

    public static void shutdown(ExecutorService pool, long budgetMillis) throws IOException {
        if (budgetMillis <= 0) {
            throw new IllegalArgumentException("Positive termination budget required");
        }
        pool.shutdownNow();
        try {
            if (!pool.awaitTermination(budgetMillis, TimeUnit.MILLISECONDS)) {
                throw new IOException("Worker pool termination unconfirmed");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while awaiting worker pool termination", interrupted);
        }
    }
}
