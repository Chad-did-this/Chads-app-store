package com.chad.laptopreplacement.connection;

import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class KeyboardReportWorkerScheduler {
    private static final long DISCONNECT_RELEASE_TIMEOUT_MILLISECONDS = 80;
    private final ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task,"Keyboard report sender");
        return thread;
    });





    KeyboardReportWorkerScheduler() {
        executor.setRemoveOnCancelPolicy(true);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }





    ScheduledFuture<?> schedule(Runnable task,long delayMilliseconds) {
        return executor.schedule(task,delayMilliseconds,TimeUnit.MILLISECONDS);
    }





    Future<?> releaseRetiredTarget(KeyboardReportTransmissionQueue.Target previous) {
        return executor.submit(() -> KeyboardReportTransmissionWorker.submit(previous,new byte[8]));
    }





    static void awaitDisconnectRelease(Future<?> release) {
        if (release == null) return;

        try {
            release.get(DISCONNECT_RELEASE_TIMEOUT_MILLISECONDS,TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            release.cancel(false);
        } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException failure) {
            release.cancel(false);
        }
    }





    void close() {
        executor.shutdown();
    }
}
