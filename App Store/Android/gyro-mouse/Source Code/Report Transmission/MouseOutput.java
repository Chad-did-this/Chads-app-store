package com.chad.gyromouse.transmission;

import com.chad.gyromouse.reports.MouseReport;

import java.util.ArrayDeque;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class MouseOutput {
    private static final int MAX_PENDING_MOVEMENT = 127 * 2;
    private static final long MAX_MOTION_AGE = TimeUnit.MILLISECONDS.toNanos(120);
    private static final long MAX_BACKOFF = TimeUnit.MILLISECONDS.toNanos(200);

    public interface Target {
        boolean send(int buttons, int x, int y, int wheel);
    }


    private static final class Report {
        final Target target;
        final int buttons;
        final boolean edge;
        int x, y, wheel;
        long updated;

        Report(Target target, int buttons, int x, int y, int wheel, boolean edge) {
            this.target = target;
            this.buttons = buttons;
            this.x = x;
            this.y = y;
            this.wheel = wheel;
            this.edge = edge;
            updated = System.nanoTime();
        }


        boolean expired(long now) {
            return !edge && now - updated > MAX_MOTION_AGE;
        }


        boolean hasMovement() {
            return x != 0 || y != 0 || wheel != 0;
        }
    }


    private final Object queueLock = new Object();
    private final Object transportLock = new Object();
    private final ArrayDeque<Report> queue = new ArrayDeque<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private volatile Target target;
    private long interval = intervalFor(120);
    private long nextSend = System.nanoTime();
    private int failures;
    private boolean scheduled, closed;


    private static long intervalFor(int rate) {
        return (1_000_000_000L + rate - 1) / rate;
    }


    public void setReportRate(int rate) {
        if (rate != 20 && rate != 30 && rate != 60 && rate != 90
                && (rate < 120 || rate > 240 || rate % 20 != 0)) {
            throw new IllegalArgumentException("Choose 20, 30, 60, 90 or 120 to 240 in steps of 20 reports per second");
        }

        synchronized (queueLock) {
            interval = intervalFor(rate);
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

            long now = System.nanoTime();
            Report tail = queue.peekLast();

            if (tail != null && tail.expired(now)) {
                queue.removeLast();
                tail = queue.peekLast();
            }

            if (!edge && tail != null && !tail.edge && tail.target == current
                    && tail.buttons == buttons && !tail.expired(now)) {
                tail.x = bounded(tail.x, x);
                tail.y = bounded(tail.y, y);
                tail.wheel = bounded(tail.wheel, wheel);
                tail.updated = now;
            } else {
                queue.addLast(new Report(current, buttons,
                        edge ? x : bounded(0, x),
                        edge ? y : bounded(0, y),
                        edge ? wheel : bounded(0, wheel), edge));
            }

            schedule();
        }
    }


    private static int bounded(int previous, int delta) {
        return (int)Math.max(-MAX_PENDING_MOVEMENT,
                Math.min(MAX_PENDING_MOVEMENT, (long)previous + delta));
    }


    private void schedule() {
        if (scheduled || closed || queue.isEmpty()) return;

        scheduled = true;
        long delay = Math.max(0L, nextSend - System.nanoTime());
        worker.schedule(this::sendOne, delay, TimeUnit.NANOSECONDS);
    }


    private void sendOne() {
        Report report;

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

            do {
                report = queue.pollFirst();
            } while (report != null && (report.target != target
                    || report.expired(now) || (!report.edge && !report.hasMovement())));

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

                    if (report.hasMovement() && !report.expired(now)) {
                        queue.addFirst(report);
                    }
                } else {
                    failures = Math.min(5, failures + 1);

                    if (report.edge || !report.expired(now)) {
                        queue.addFirst(report);
                    }
                }

                long delay = Math.min(MAX_BACKOFF, interval * (1L << failures));
                nextSend = Math.max(sendStarted + delay, now + interval / 4);
            }

            scheduled = false;
            schedule();
        }
    }


    public void discardMotion() {
        synchronized (queueLock) {
            queue.removeIf(report -> !report.edge);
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

