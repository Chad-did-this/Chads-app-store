package com.chad.laptopreplacement.connection;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;

public final class KeyboardReportTransmissionQueue {
    public interface Target {
        boolean send(byte[] data);
    }

    static final int MAXIMUM_PENDING_REPORTS = 12000;
    static final int MAXIMUM_FAILURES = 5;
    static final long REPORT_INTERVAL_MILLISECONDS = 14;

    final Object stateLock = new Object();
    final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    final KeyboardReportWorkerScheduler scheduler = new KeyboardReportWorkerScheduler();

    Target target;
    byte[] held = new byte[8];
    ScheduledFuture<?> pending;
    long generation;
    long failedBatches;
    int failures;
    boolean neutralRequired;
    boolean closed;





    public long failedBatches() {
        synchronized (stateLock) {
            return failedBatches;
        }
    }





    public byte[] current() {
        synchronized (stateLock) {
            return Arrays.copyOf(held,held.length);
        }
    }





    public void setTarget(Target next) {
        synchronized (stateLock) {
            if (!closed) replaceTarget(next);
        }
    }





    private Future<?> replaceTarget(Target next) {
        Target previous = target;
        invalidatePending();
        target = next;
        held = new byte[8];
        neutralRequired = next != null;

        Future<?> release = previous == null ? null
                : scheduler.releaseRetiredTarget(previous);

        schedule(0);
        return release;
    }





    public void cancel() {
        synchronized (stateLock) {
            if (closed) return;

            invalidatePending();
            neutralRequired = target != null;
            schedule(0);
        }
    }





    private void invalidatePending() {
        generation++;

        if (pending != null) pending.cancel(false);

        pending = null;
        queue.clear();
        failures = 0;
    }





    void schedule(long delayMilliseconds) {
        if (closed || target == null || pending != null
                || (!neutralRequired && queue.isEmpty())) return;

        long scheduledGeneration = generation;
        pending = scheduler.schedule(
                () -> KeyboardReportTransmissionWorker.sendNext(this,scheduledGeneration),
                delayMilliseconds);
    }





    private boolean add(List<byte[]> reports) {
        if (reports == null || reports.isEmpty()) return false;

        synchronized (stateLock) {
            if (closed || target == null
                    || queue.size()+reports.size() > MAXIMUM_PENDING_REPORTS) return false;

            queue.addAll(reports);
            schedule(0);
            return true;
        }
    }





    public boolean shortcut(int modifiers,int... keys) {
        return add(KeyboardReportBatchEncoder.shortcut(modifiers,keys));
    }





    public boolean type(String value) {
        return add(KeyboardReportBatchEncoder.text(value));
    }





    void releaseBeforeDisconnect() {
        Future<?> release;

        synchronized (stateLock) {
            if (closed) return;
            release = replaceTarget(null);
        }

        KeyboardReportWorkerScheduler.awaitDisconnectRelease(release);
    }





    public void close() {
        synchronized (stateLock) {
            if (closed) return;

            replaceTarget(null);
            closed = true;
            scheduler.close();
        }
    }
}
