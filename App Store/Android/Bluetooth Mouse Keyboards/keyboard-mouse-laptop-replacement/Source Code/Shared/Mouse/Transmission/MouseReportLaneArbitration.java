package com.chad.laptopreplacement.transmission;

final class MouseReportLaneArbitration {
    static int choose(PendingMouseReportLanes lanes,int oldestLane,int lastLane) {
        if (oldestLane != lastLane) return oldestLane;

        PendingMouseReport barrier = lanes.buttons.peekFirst();

        for (int offset = 1; offset < 3; offset++) {
            int index = (lastLane+offset)%3;
            PendingMouseReport candidate = lanes.dataLane(index).peekFirst();

            if (candidate != null && (barrier == null || candidate.order < barrier.order)) {
                return index;
            }
        }
        return oldestLane;
    }
}
