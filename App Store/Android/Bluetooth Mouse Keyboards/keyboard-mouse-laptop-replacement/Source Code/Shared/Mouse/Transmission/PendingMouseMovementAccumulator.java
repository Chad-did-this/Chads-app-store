package com.chad.laptopreplacement.transmission;

final class PendingMouseMovementAccumulator {
    private static final int MAX_PENDING_MOVEMENT = 127 * 2;

    static int bounded(int previous, int delta) {
        return (int)Math.max(-MAX_PENDING_MOVEMENT,
                Math.min(MAX_PENDING_MOVEMENT, (long)previous + delta));
    }



    static boolean canMerge(PendingMouseReport tail, MouseReportTransmissionController.Target target, int buttons, long now, boolean pan) {
        return tail != null && !tail.edge && tail.target == target
                && tail.buttons == buttons && tail.pan == pan && !tail.expired(now);
    }



    static void add(PendingMouseReport report, int x, int y, int wheel, long now) {
        report.x = bounded(report.x, x);
        report.y = bounded(report.y, y);
        report.wheel = bounded(report.wheel, wheel);
        report.updated = now;
    }
}
