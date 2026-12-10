package com.chads.localvpn.core.concurrency;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class NetworkDeadlineScheduler {

    private static final int NETWORK_DEADLINE_WORKER_COUNT = 1;

    private static final ScheduledThreadPoolExecutor NETWORK_DEADLINE_EXECUTOR = createNetworkDeadlineExecutor();

    private NetworkDeadlineScheduler() {}

    private static ScheduledThreadPoolExecutor createNetworkDeadlineExecutor() {

        ScheduledThreadPoolExecutor deadlineExecutor = new ScheduledThreadPoolExecutor(NETWORK_DEADLINE_WORKER_COUNT, scheduledTask -> {
            Thread deadlineWorkerThread = new Thread(scheduledTask, "vpn-network-deadline");
            deadlineWorkerThread.setDaemon(true);
            return deadlineWorkerThread;
        });

        deadlineExecutor.setRemoveOnCancelPolicy(true);

        return deadlineExecutor;
    }

    public static ScheduledFuture<?> scheduleNetworkDeadlineCallback(Runnable deadlineCallback, long deadlineDelay, TimeUnit deadlineTimeUnit) {

        return NETWORK_DEADLINE_EXECUTOR.schedule(deadlineCallback, deadlineDelay, deadlineTimeUnit);
    }
}
