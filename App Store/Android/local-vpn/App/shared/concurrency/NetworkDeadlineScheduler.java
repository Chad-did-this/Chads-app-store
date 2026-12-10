package com.chads.localvpn.core.concurrency;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class NetworkDeadlineScheduler {
    private static final ScheduledThreadPoolExecutor TIMER = createTimer();

    private NetworkDeadlineScheduler() {}

    private static ScheduledThreadPoolExecutor createTimer() {
        ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, "vpn-network-deadline");
            thread.setDaemon(true);
            return thread;
        });
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    public static ScheduledFuture<?> schedule(Runnable cancellation, long delay, TimeUnit unit) {
        return TIMER.schedule(cancellation, delay, unit);
    }
}
