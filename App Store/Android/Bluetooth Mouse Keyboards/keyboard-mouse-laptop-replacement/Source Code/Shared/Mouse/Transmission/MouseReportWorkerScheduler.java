package com.chad.laptopreplacement.transmission;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class MouseReportWorkerScheduler {
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "Mouse report sender");
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        return thread;
    });

    void schedule(Runnable task, long delay) {
        worker.schedule(task, delay, TimeUnit.NANOSECONDS);
    }

    void close() { worker.shutdownNow(); }
}
