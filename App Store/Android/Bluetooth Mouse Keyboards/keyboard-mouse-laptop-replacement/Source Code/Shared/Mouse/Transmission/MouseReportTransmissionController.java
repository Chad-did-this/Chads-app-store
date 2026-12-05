package com.chad.laptopreplacement.transmission;

import java.util.ArrayDeque;

public final class MouseReportTransmissionController {

    public interface Target {
        boolean send(int buttons, int x, int y, int wheel);
        default boolean sendPan(int ticks) { return false; }
    }

    static final int MAX_QUEUE_REPORTS = 64;
    static final int MAX_FAILURES = 5;
    volatile Runnable failureListener = () -> {};
    int latestButtons;
    final Object queueLock = new Object();
    final Object transportLock = new Object();
    final ArrayDeque<PendingMouseReport> queue = new ArrayDeque<>();
    final MouseReportWorkerScheduler worker = new MouseReportWorkerScheduler();
    final MouseReportTransmissionClock clock = new MouseReportTransmissionClock();
    final MouseReportTransmissionStatistics stats = new MouseReportTransmissionStatistics();
    volatile Target target;
    int failures;
    long motionGeneration;
    long statisticsGeneration;
    volatile long resetGeneration;
    boolean scheduled, closed;

    public void setReportRate(int rate) {
        synchronized (queueLock) {
            clock.setRate(rate);
            stats.rate(rate);
        }
    }

    public void onRepeatedFailure(Runnable listener) {
        failureListener = listener == null ? () -> {} : listener;
    }

    public String statistics() { return stats.summary(); }

    public void resetStatistics() {
        synchronized (queueLock) {
            statisticsGeneration++;
            stats.reset();
            stats.observeQueueDepth(queue.size());
        }
    }

    public void setTarget(Target next) {
        synchronized (queueLock) {
            target = next;
            latestButtons = 0;
            resetGeneration++;
            motionGeneration++;
            queue.clear();
            failures = 0;
            clock.reset(System.nanoTime());
        }
    }

    public void enqueue(int buttons, int x, int y, int wheel, boolean edge) {
        enqueueReport(buttons,x,y,wheel,edge,false);
    }

    public void enqueuePan(int buttons,int ticks) {
        if(ticks!=0) enqueueReport(buttons,0,0,ticks,false,true);
    }

    private void enqueueReport(int buttons,int x,int y,int wheel,boolean edge,boolean pan) { PendingMouseReportQueue.enqueueReport(this,buttons,x,y,wheel,edge,pan); }

    void schedule() {
        stats.observeQueueDepth(queue.size());
        if (scheduled || closed || queue.isEmpty()) return;

        scheduled = true;
        long delay = clock.delay(System.nanoTime());
        worker.schedule(this::sendOne, delay);
    }

    private void sendOne() { MouseReportTransmissionWorker.sendOne(this); }

    public void discardMotion() {
        synchronized (queueLock) {
            motionGeneration++;
            queue.removeIf(report -> !report.edge);
        }
    }

    public void resetToNeutral() {
        synchronized (queueLock) {
            resetGeneration++;
            motionGeneration++;
            latestButtons = 0;
            queue.clear();
            failures = 0;
            clock.reset(System.nanoTime());
            if (closed || target == null) return;
            queue.addLast(new PendingMouseReport(target,0,0,0,0,true));
            schedule();
        }
    }

    public void releaseAndClear() {
        Target previous;

        synchronized (queueLock) {
            previous = target;
            target = null;
            resetGeneration++;
            motionGeneration++;
            queue.clear();
            failures = 0;
        }

        synchronized (transportLock) {
            if (previous != null) {
                MouseReportSubmission.submit(previous, 0, 0, 0, 0);
            }
        }
    }

    public void close() {
        synchronized (queueLock) {
            closed = true;
        }

        releaseAndClear();
        worker.close();
    }
}
