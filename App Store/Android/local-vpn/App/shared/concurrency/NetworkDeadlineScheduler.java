package com.chads.localvpn.core.concurrency;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class NetworkDeadlineScheduler {
    private static final ScheduledThreadPoolExecutor NETWORK_DEADLINE_EXECUTOR = createNetworkDeadlineExecutor();

    private NetworkDeadlineScheduler() {}

    private static ScheduledThreadPoolExecutor createNetworkDeadlineExecutor() {
        ScheduledThreadPoolExecutor deadlineExecutor = new ScheduledThreadPoolExecutor(1, scheduledTask -> {
            Thread deadlineWorkerThread = new Thread(scheduledTask, "vpn-network-deadline");
            deadlineWorkerThread.setDaemon(true);
            return deadlineWorkerThread;
        });

        deadlineExecutor.setRemoveOnCancelPolicy(true);

        return deadlineExecutor;
    }

    public static ScheduledFuture<?> schedule(Runnable deadlineCallback, long deadlineDelay, TimeUnit deadlineTimeUnit) {
        return NETWORK_DEADLINE_EXECUTOR.schedule(deadlineCallback, deadlineDelay, deadlineTimeUnit);
    }
}
