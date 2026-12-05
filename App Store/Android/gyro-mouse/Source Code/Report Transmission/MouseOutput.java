package com.chad.gyromouse.transmission;

import com.chad.gyromouse.reports.MouseReport;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class MouseOutput {

    public interface Target {
        boolean send(int buttons, int x, int y, int wheel);
    }


    private final Object queueLock = new Object();
    private final Object transportLock = new Object();
    private final ReportQueue queue = new ReportQueue();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private volatile Target target;
    private long interval = ReportTiming.intervalFor(120);
    private long nextSend = System.nanoTime();
    private int failures;
    private long motionGeneration;
    private boolean scheduled, closed;


    public void setReportRate(int rate) {
        if (rate != 20 && rate != 30 && rate != 60 && rate != 90
                && (rate < 120 || rate > 240 || rate % 20 != 0)) {
            throw new IllegalArgumentException("Choose 20, 30, 60, 90 or 120 to 240 in steps of 20 reports per second");
        }

        synchronized (queueLock) {
            interval = ReportTiming.intervalFor(rate);
        }
    }


    public void setTarget(Target next) {
        synchronized (queueLock) {
            target = next;
            queue.clear();
            failures = 0;
            nextSend = System.nanoTime();
        }
    }


    public void enqueue(int buttons, int x, int y, int wheel, boolean edge) {
        synchronized (queueLock) {
            Target current = target;
            if (closed || current == null) return;

            queue.add(current, buttons, x, y, wheel, edge);

            schedule();
        }
    }


    private void schedule() {
        if (scheduled || closed || queue.isEmpty()) return;

        scheduled = true;
        long delay = Math.max(0L, nextSend - System.nanoTime());
        worker.schedule(this::sendOne, delay, TimeUnit.NANOSECONDS);
    }


    private void sendOne() {
        PendingReport report;
        long reportGeneration;

        synchronized (queueLock) {
            long now = System.nanoTime();

            if (closed) {
                scheduled = false;
                return;
            }

            if (nextSend - now > 0) {
                scheduled = false;
                schedule();
                return;
            }

            report = queue.next(target, now);
            reportGeneration = motionGeneration;

            if (report == null) {
                scheduled = false;
                return;
            }
        }

        int x = MouseReport.clamp(report.x);
        int y = MouseReport.clamp(report.y);
        int wheel = MouseReport.clamp(report.wheel);
        boolean sent = false;

        long sendStarted = System.nanoTime();
        synchronized (transportLock) {
            if (target == report.target) {
                try {
                    sent = report.target.send(report.buttons, x, y, wheel);
                } catch (RuntimeException ignored) {
                    sent = false;
                }
            }
        }

        synchronized (queueLock) {
            long now = System.nanoTime();

            if (!closed && target == report.target) {
                if (sent) {
                    failures = 0;
                    report.x -= x;
                    report.y -= y;
                    report.wheel -= wheel;

                    if (report.hasMovement() && !report.expired(now)
                            && (report.edge || reportGeneration == motionGeneration)) {
                        queue.retry(report);
                    }
                } else {
                    failures = Math.min(5, failures + 1);

                    if (report.edge || (reportGeneration == motionGeneration && !report.expired(now))) {
                        queue.retry(report);
                    }
                }

                nextSend = ReportTiming.nextSend(sendStarted, now, interval, failures);
            }

            scheduled = false;
            schedule();
        }
    }


    public void discardMotion() {
        synchronized (queueLock) {
            motionGeneration++;
            queue.discardMotion();
        }
    }


    public void releaseAndClear() {
        Target previous;

        synchronized (queueLock) {
            previous = target;
            target = null;
            queue.clear();
            failures = 0;
        }

        synchronized (transportLock) {
            if (previous != null) {
                try {
                    previous.send(0, 0, 0, 0);
                } catch (RuntimeException ignored) {}
            }
        }
    }


    public void close() {
        synchronized (queueLock) {
            closed = true;
        }

        releaseAndClear();
        worker.shutdownNow();
    }
}



