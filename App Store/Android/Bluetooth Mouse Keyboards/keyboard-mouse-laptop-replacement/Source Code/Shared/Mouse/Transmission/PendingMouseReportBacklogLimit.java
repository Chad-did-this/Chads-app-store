package com.chad.laptopreplacement.transmission;

import java.util.Iterator;

final class PendingMouseReportBacklogLimit {
    static void trim(MouseReportTransmissionController owner,long now) {
        int motionCount = 0;
        Iterator<PendingMouseReport> reports = owner.queue.iterator();

        while (reports.hasNext()) {
            PendingMouseReport report = reports.next();

            if (report.expired(now)) {
                reports.remove();
                discard(owner,report);
            } else if (!report.edge) {
                motionCount++;
            }
        }

        int excess = Math.max(motionCount-owner.clock.pendingMovementBudget(),
                owner.queue.size()-owner.MAX_QUEUE_REPORTS);

        if (excess <= 0) return;

        reports = owner.queue.iterator();

        while (reports.hasNext() && excess > 0) {
            PendingMouseReport report = reports.next();

            if (!report.edge) {
                reports.remove();
                discard(owner,report);
                excess--;
            }
        }
    }





    static void discard(MouseReportTransmissionController owner,PendingMouseReport report) {
        owner.stats.dropped(1);
        owner.stats.discardedDisplacement(report.x,report.y,report.wheel,report.pan);
    }





    static void discardAll(MouseReportTransmissionController owner) {
        for (PendingMouseReport report : owner.queue) {
            discard(owner,report);
        }
        owner.queue.clear();
    }
}
