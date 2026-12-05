package com.chad.gyromouse.transmission;

import java.util.ArrayDeque;

final class ReportQueue {
    private static final int MAX_PENDING_MOVEMENT = 127 * 2;
    private final ArrayDeque<PendingReport> reports = new ArrayDeque<>();

    void add(MouseOutput.Target target, int buttons, int x, int y, int wheel, boolean edge) {
        long now = System.nanoTime();
        PendingReport tail = reports.peekLast();
        if (tail != null && tail.expired(now)) {
            reports.removeLast();
            tail = reports.peekLast();
        }
        if (!edge && tail != null && !tail.edge && tail.target == target
                && tail.buttons == buttons && !tail.expired(now)) {
            tail.x = bounded(tail.x, x);
            tail.y = bounded(tail.y, y);
            tail.wheel = bounded(tail.wheel, wheel);
            tail.updated = now;
        } else {
            reports.addLast(new PendingReport(target, buttons,
                    edge ? x : bounded(0, x),
                    edge ? y : bounded(0, y),
                    edge ? wheel : bounded(0, wheel), edge));
        }
    }

    PendingReport next(MouseOutput.Target target, long now) {
        PendingReport report;
        do {
            report = reports.pollFirst();
        } while (report != null && (report.target != target
                || report.expired(now) || (!report.edge && !report.hasMovement())));
        return report;
    }

    void retry(PendingReport report) { reports.addFirst(report); }
    boolean isEmpty() { return reports.isEmpty(); }
    void clear() { reports.clear(); }
    void discardMotion() { reports.removeIf(report -> !report.edge); }

    private static int bounded(int previous, int delta) {
        return (int)Math.max(-MAX_PENDING_MOVEMENT,
                Math.min(MAX_PENDING_MOVEMENT, (long)previous + delta));
    }
}
