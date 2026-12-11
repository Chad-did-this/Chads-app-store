package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.NetworkDeadlineScheduler;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class TcpConnectionProgressMonitor implements AutoCloseable {

    private final long idleTimeoutNanoseconds;
    private final Runnable onConnectionIdleTimeout;
    private long lastSuccessfulTransferNanoseconds = System.nanoTime();
    private boolean monitorClosed;
    private ScheduledFuture<?> scheduledIdleCheck;

    public TcpConnectionProgressMonitor(int idleTimeoutMilliseconds, Runnable onConnectionIdleTimeout) {

        if (idleTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive TCP idle budget required");
        }
        idleTimeoutNanoseconds = TimeUnit.MILLISECONDS.toNanos(idleTimeoutMilliseconds);
        this.onConnectionIdleTimeout = onConnectionIdleTimeout;
        scheduledIdleCheck = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(this::checkConnectionIdleDeadline,
            idleTimeoutNanoseconds, TimeUnit.NANOSECONDS);
    }

    public synchronized void recordSuccessfulDataTransfer() {

        if (!monitorClosed) {

            lastSuccessfulTransferNanoseconds = System.nanoTime();
        }
    }

    public synchronized boolean isConnectionProgressMonitorActive() {

        return !monitorClosed;
    }

    private void checkConnectionIdleDeadline() {

        synchronized (this) {
            if (monitorClosed) {
                return;
            }
            long remainingIdleTimeNanoseconds = calculateRemainingIdleTimeNanoseconds();
            if (remainingIdleTimeNanoseconds > 0) {
                scheduledIdleCheck = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(this::checkConnectionIdleDeadline,
                    remainingIdleTimeNanoseconds, TimeUnit.NANOSECONDS);
                return;
            }
            monitorClosed = true;
        }
        onConnectionIdleTimeout.run();
    }

    private long calculateRemainingIdleTimeNanoseconds() {

        return idleTimeoutNanoseconds - (System.nanoTime() - lastSuccessfulTransferNanoseconds);
    }

    public synchronized void close() {

        monitorClosed = true;
        scheduledIdleCheck.cancel(false);
    }
}
