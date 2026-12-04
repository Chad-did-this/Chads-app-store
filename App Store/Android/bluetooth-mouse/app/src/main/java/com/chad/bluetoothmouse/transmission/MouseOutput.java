package com.chad.bluetoothmouse.transmission;

import com.chad.bluetoothmouse.reports.MouseReport;

import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MouseOutput {
    private static final int MAX_PENDING_MOVEMENT = 127 * 4;
    public interface Target {
        boolean send(int buttons, int x, int y, int wheel);
    }

    private static final class Report {
        final Target target;
        final int buttons;
        final boolean edge;
        int x, y, wheel;

        Report(Target target, int buttons, int x, int y, int wheel, boolean edge) {
            this.target = target;
            this.buttons = buttons;
            this.x = x;
            this.y = y;
            this.wheel = wheel;
            this.edge = edge;
        }
    }

    private final Object queueLock = new Object();
    private final Object transportLock = new Object();
    private final ArrayDeque<Report> queue = new ArrayDeque<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile Target target;
    private boolean draining, closed;

    public void setTarget(Target next) {
        synchronized (queueLock) {
            target = next;
            queue.clear();
        }
    }

    public void enqueue(int buttons, int x, int y, int wheel, boolean edge) {
        synchronized (queueLock) {
            Target current = target;
            if (closed || current == null) return;
            Report tail = queue.peekLast();
            if (!edge && tail != null && !tail.edge && tail.target == current && tail.buttons == buttons) {
                tail.x = bounded(tail.x, x);
                tail.y = bounded(tail.y, y);
                tail.wheel = bounded(tail.wheel, wheel);
            } else {
                queue.addLast(new Report(current, buttons,
                        edge ? x : bounded(0, x),
                        edge ? y : bounded(0, y),
                        edge ? wheel : bounded(0, wheel), edge));
            }
            if (!draining) {
                draining = true;
                worker.execute(this::drain);
            }
        }
    }

    private static int bounded(int previous, int delta) {
        return (int)Math.max(-MAX_PENDING_MOVEMENT,
                Math.min(MAX_PENDING_MOVEMENT, (long)previous + delta));
    }

    private void drain() {
        while (true) {
            Report report;
            synchronized (queueLock) {
                report = queue.pollFirst();
                if (report == null) {
                    draining = false;
                    return;
                }
            }
            synchronized (transportLock) {
                if (target != report.target) continue;
                do {
                    int x = MouseReport.clamp(report.x);
                    int y = MouseReport.clamp(report.y);
                    int wheel = MouseReport.clamp(report.wheel);
                    if (target != report.target || !report.target.send(report.buttons,x,y,wheel)) break;
                    report.x -= x;
                    report.y -= y;
                    report.wheel -= wheel;
                } while (report.x != 0 || report.y != 0 || report.wheel != 0);
            }
        }
    }

    public void releaseAndClear() {
        Target previous;
        synchronized (queueLock) {
            previous = target;
            target = null;
            queue.clear();
        }
        synchronized (transportLock) {
            if (previous != null) previous.send(0,0,0,0);
        }
    }

    public void close() {
        releaseAndClear();
        synchronized (queueLock) {
            closed = true;
            worker.shutdown();
        }
    }
}
