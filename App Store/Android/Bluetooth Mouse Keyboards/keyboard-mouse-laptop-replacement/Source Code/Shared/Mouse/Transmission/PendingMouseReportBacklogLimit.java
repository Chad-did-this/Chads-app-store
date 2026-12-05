package com.chad.laptopreplacement.transmission;

import java.util.ArrayDeque;
import java.util.Iterator;

final class PendingMouseReportBacklogLimit {
    static void trim(MouseReportTransmissionController owner,long now) {
        PendingMouseReportLanes lanes = owner.queue;
        int budget = owner.clock.pendingMovementBudget();

        for (int i = 0; i < 3; i++) {
            ArrayDeque<PendingMouseReport> lane = lanes.dataLane(i);
            Iterator<PendingMouseReport> reports = lane.iterator();

            while (reports.hasNext()) {
                PendingMouseReport report = reports.next();
                if (report.expired(now)) {
                    reports.remove();
                    discard(owner,report);
                }
            }

            while (lane.size() > budget) discard(owner,lane.removeFirst());
        }

        while (lanes.size() > owner.MAX_QUEUE_REPORTS) {
            PendingMouseReport oldest = oldestData(lanes);
            if (oldest == null) break;

            lanes.remove(oldest);
            discard(owner,oldest);
        }
    }





    private static PendingMouseReport oldestData(PendingMouseReportLanes lanes) {
        PendingMouseReport oldest = null;

        for (int i = 0; i < 3; i++) {
            PendingMouseReport candidate = lanes.dataLane(i).peekFirst();
            if (candidate != null && (oldest == null || candidate.order < oldest.order)) oldest = candidate;
        }
        return oldest;
    }





    static void discard(MouseReportTransmissionController owner,PendingMouseReport report) {
        owner.stats.dropped(1);
        owner.stats.discardedDisplacement(report.x,report.y,report.wheel,report.pan);
    }





    static void discardAll(MouseReportTransmissionController owner) {
        PendingMouseReportLanes lanes = owner.queue;
        for (PendingMouseReport report : lanes.buttons) discard(owner,report);
        for (int i = 0; i < 3; i++) {
            for (PendingMouseReport report : lanes.dataLane(i)) discard(owner,report);
        }
        lanes.clear();
    }
}
