package com.chad.gyromouse.transmission;

import com.chad.gyromouse.reports.MouseReport;

import java.util.ArrayDeque;

public final class MouseOutput {

    public interface Target {
        boolean send(int buttons, int x, int y, int wheel);
        default boolean sendPan(int ticks) { return false; }
    }




    private static final int MAX_QUEUE_REPORTS = 64;
    private static final int MAX_FAILURES = 5;
    private volatile Runnable failureListener = () -> {};
    private int latestButtons;
    private final Object queueLock = new Object();
    private final Object transportLock = new Object();
    private final ArrayDeque<PendingMouseReport> queue = new ArrayDeque<>();
    private final ReportScheduler worker = new ReportScheduler();
    private final ReportClock clock = new ReportClock();
    private final TransmissionStatistics stats = new TransmissionStatistics();
    private volatile Target target;
    private int failures;
    private long motionGeneration;
    private volatile long resetGeneration;
    private boolean scheduled, closed;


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

    public void resetStatistics() { stats.reset(); }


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



    private void enqueueReport(int buttons,int x,int y,int wheel,boolean edge,boolean pan) {
        synchronized (queueLock) {
            Target current = target;
            if (closed || current == null) return;

            latestButtons = buttons;
            long now = System.nanoTime();
            if (!scheduled && queue.isEmpty() && clock.delay(now) == 0) clock.reset(now);
            PendingMouseReport tail = queue.peekLast();

            if (tail != null && tail.expired(now)) {
                queue.removeLast();
                stats.dropped(1);
                tail = queue.peekLast();
            }

            if (!edge && MovementAccumulator.canMerge(tail, current, buttons, now, pan)) {
                MovementAccumulator.add(tail, x, y, wheel, now);
            } else {
                queue.addLast(new PendingMouseReport(current, buttons,
                        edge ? x : MovementAccumulator.bounded(0, x),
                        edge ? y : MovementAccumulator.bounded(0, y),
                        edge ? wheel : MovementAccumulator.bounded(0, wheel), edge, pan));
            }

            if (queue.size() > MAX_QUEUE_REPORTS) {
                resetGeneration++;
                motionGeneration++;
                stats.dropped(queue.size());
                stats.recovery();
                queue.clear();
                queue.addLast(new PendingMouseReport(current,latestButtons,0,0,0,true));
            }
            schedule();
        }
    }


    private void schedule() {
        if (scheduled || closed || queue.isEmpty()) return;

        scheduled = true;
        long delay = clock.delay(System.nanoTime());
        worker.schedule(this::sendOne, delay);
    }


    private void sendOne() {
        PendingMouseReport report;
        long lateness;
        long selectedGeneration;
        long selectedReset;

        synchronized (queueLock) {
            long now = System.nanoTime();

            if (closed) {
                scheduled = false;
                return;
            }

            if (clock.delay(now) > 0) {
                scheduled = false;
                schedule();
                return;
            }

            while (true) {
                report=queue.pollFirst();
                if(report==null) break;
                if(report.target==target && !report.expired(now) && (report.edge || report.hasMovement())) break;
                stats.dropped(1);
            }

            if (report == null) {
                scheduled = false;
                return;
            }
            lateness = clock.lateness(now);
            selectedGeneration = motionGeneration;
            selectedReset = resetGeneration;
        }

        int x = MouseReport.clamp(report.x);
        int y = MouseReport.clamp(report.y);
        int wheel = MouseReport.clamp(report.wheel);
        boolean sent = false;
        long started;
        long finished;

        synchronized (transportLock) {
            started = System.nanoTime();
            if (target == report.target && selectedReset == resetGeneration) {
                sent = report.pan ? ReportSender.submitPan(report.target,wheel) : ReportSender.submit(report.target, report.buttons, x, y, wheel);
            }
            finished = System.nanoTime();
        }

        boolean notifyFailure = false;
        synchronized (queueLock) {
            long now = System.nanoTime();

            if (!closed && target == report.target && selectedReset == resetGeneration) {
                if (sent) {
                    failures = 0;
                    report.x -= x;
                    report.y -= y;
                    report.wheel -= wheel;

                    if (report.hasMovement() && !report.expired(now) && (report.edge || selectedGeneration == motionGeneration)) {
                        queue.addFirst(report);
                    }
                } else {
                    if(!report.edge && failures<MAX_FAILURES-1) stats.dropped(1);
                    failures = Math.min(MAX_FAILURES, failures + 1);
                    if (failures >= MAX_FAILURES) {
                        // Stop replaying stale edges. The next fresh event carries the current button mask.
                        stats.dropped(queue.size()+1);
                        stats.recovery();
                        queue.clear();
                        notifyFailure = true;
                    } else if (report.edge) {
                        queue.addFirst(report);
                    }
                }

                if (notifyFailure) {
                    failures = 0;
                    clock.afterAttempt(started, finished, 0);
                } else {
                    // Fresh motion must not wait behind a long exponential retry delay.
                    // Button transitions still use backoff and ordered retry.
                    clock.afterAttempt(started, finished, report.edge ? failures : Math.min(1,failures));
                }
                stats.record(started, finished, lateness, report.updated, sent, x != 0 || y != 0);
            }

            scheduled = false;
            schedule();
        }
        if (notifyFailure) failureListener.run();
    }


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
                ReportSender.submit(previous, 0, 0, 0, 0);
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
