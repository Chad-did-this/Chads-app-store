package com.chads.localvpn.core.concurrency;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class NetworkActivityDeadline implements AutoCloseable {

    private final long idleTimeoutNanoseconds;
    private final Runnable requestIdleConnectionCancellation;
    private long lastSuccessfulTrafficNanoseconds = System.nanoTime();
    private boolean deadlineClosed;
    private ScheduledFuture<?> scheduledIdleCheck;

    public NetworkActivityDeadline(int idleTimeoutMilliseconds, Runnable requestIdleConnectionCancellation) {

        if (idleTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive network idle budget required");
        }

        idleTimeoutNanoseconds = TimeUnit.MILLISECONDS.toNanos(idleTimeoutMilliseconds);
        this.requestIdleConnectionCancellation = requestIdleConnectionCancellation;
        scheduledIdleCheck = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(
            this::checkConnectionIdleDeadline, idleTimeoutNanoseconds, TimeUnit.NANOSECONDS);
    }

    public synchronized void recordSuccessfulTraffic() {

        if (!deadlineClosed) {
            lastSuccessfulTrafficNanoseconds = System.nanoTime();
        }
    }

    public synchronized boolean isConnectionActive() {

        return !deadlineClosed;
    }

    private void checkConnectionIdleDeadline() {

        synchronized (this) {
            if (deadlineClosed) {
                return;
            }

            long remainingNanoseconds = idleTimeoutNanoseconds - (System.nanoTime() - lastSuccessfulTrafficNanoseconds);

            if (remainingNanoseconds > 0) {
                scheduledIdleCheck = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(
                    this::checkConnectionIdleDeadline, remainingNanoseconds, TimeUnit.NANOSECONDS);
                return;
            }

            deadlineClosed = true;
        }

        requestIdleConnectionCancellation.run();
    }

    @Override
    public synchronized void close() {

        deadlineClosed = true;
        scheduledIdleCheck.cancel(false);
    }
}
