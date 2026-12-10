package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.NetworkDeadlineScheduler;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class TcpConnectionProgressMonitor implements AutoCloseable {
    private final long idleNanos;
    private final Runnable timedOut;
    private long lastActivity = System.nanoTime();
    private boolean closed;
    private ScheduledFuture<?> expiration;

    public TcpConnectionProgressMonitor(int idleMillis, Runnable timedOut) {
        if (idleMillis <= 0) {
            throw new IllegalArgumentException("Positive TCP idle budget required");
        }
        idleNanos = TimeUnit.MILLISECONDS.toNanos(idleMillis);
        this.timedOut = timedOut;
        expiration = NetworkDeadlineScheduler.schedule(this::check, idleNanos, TimeUnit.NANOSECONDS);
    }

    public synchronized void transferred() {
        if (!closed) lastActivity = System.nanoTime();
    }

    public synchronized boolean active() {

        return !closed;
    }

    private void check() {
        synchronized (this) {
            if (closed) {
                return;
            }
            long remaining = idleNanos - (System.nanoTime() - lastActivity);
            if (remaining > 0) {
                expiration = NetworkDeadlineScheduler.schedule(this::check, remaining, TimeUnit.NANOSECONDS);
                return;
            }
            closed = true;
        }
        timedOut.run();
    }

    public synchronized void close() {
        closed = true;
        expiration.cancel(false);
    }
}
