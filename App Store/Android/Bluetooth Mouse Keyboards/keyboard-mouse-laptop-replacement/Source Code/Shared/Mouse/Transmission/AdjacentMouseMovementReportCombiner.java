package com.chad.laptopreplacement.transmission;

final class AdjacentMouseMovementReportCombiner {
    static void combine(MouseReportTransmissionController owner,PendingMouseReport first,long now) {
        if (first.edge) return;

        while (true) {
            PendingMouseReport next = owner.queue.peekFirst();

            if (next == null || next.edge || next.order <= first.order || next.target != first.target
                    || next.buttons != first.buttons || next.pan != first.pan
                    || next.expired(now)) {
                return;
            }

            int horizontal = first.x+next.x;
            int vertical = first.y+next.y;
            int scroll = first.wheel+next.wheel;

            if (!fitsReport(horizontal) || !fitsReport(vertical) || !fitsReport(scroll)) return;

            owner.queue.remove(next);
            first.x = horizontal;
            first.y = vertical;
            first.wheel = scroll;
            first.updated = Math.max(first.updated,next.updated);
        }
    }





    private static boolean fitsReport(int movement) {
        return movement >= -127 && movement <= 127;
    }
}
