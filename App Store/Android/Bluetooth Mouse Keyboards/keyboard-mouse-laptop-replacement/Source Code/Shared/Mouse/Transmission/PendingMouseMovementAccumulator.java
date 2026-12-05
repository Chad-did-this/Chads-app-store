package com.chad.laptopreplacement.transmission;

import java.util.concurrent.TimeUnit;
import com.chad.laptopreplacement.reports.MouseHidReportEncoder;

final class PendingMouseMovementAccumulator {
    private static final long MAXIMUM_MERGE_SPAN = TimeUnit.MILLISECONDS.toNanos(8);
    private static final int MAXIMUM_REPORT_AXIS = 127;





    static void append(MouseReportTransmissionController owner,
                       MouseReportTransmissionController.Target target,
                       int buttons, int x, int y, int wheel, boolean pan, long now) {
        int capacity = MAXIMUM_REPORT_AXIS * owner.clock.pendingMovementBudget();
        int horizontal = boundInput(x,capacity);
        int vertical = boundInput(y,capacity);
        int scroll = boundInput(wheel,capacity);

        owner.stats.discardedDisplacement(
                x-horizontal,y-vertical,wheel-scroll,pan);

        PendingMouseReport tail = owner.queue.mergeTail(horizontal,vertical,scroll,pan);
        if (canMerge(tail,target,buttons,pan,now)) {
            int horizontalAdded = MouseHidReportEncoder.clamp(tail.x+horizontal)-tail.x;
            int verticalAdded = MouseHidReportEncoder.clamp(tail.y+vertical)-tail.y;
            int scrollAdded = MouseHidReportEncoder.clamp(tail.wheel+scroll)-tail.wheel;

            tail.x += horizontalAdded;
            tail.y += verticalAdded;
            tail.wheel += scrollAdded;
            if (horizontalAdded != 0 || verticalAdded != 0 || scrollAdded != 0) tail.updated = now;

            horizontal -= horizontalAdded;
            vertical -= verticalAdded;
            scroll -= scrollAdded;

            if (!tail.hasMovement()) owner.queue.remove(tail);
        }

        while (horizontal != 0 || vertical != 0 || scroll != 0) {
            int horizontalChunk = MouseHidReportEncoder.clamp(horizontal);
            int verticalChunk = MouseHidReportEncoder.clamp(vertical);
            int scrollChunk = MouseHidReportEncoder.clamp(scroll);

            owner.queue.addLast(new PendingMouseReport(target,buttons,
                    horizontalChunk,verticalChunk,scrollChunk,false,pan,now));

            horizontal -= horizontalChunk;
            vertical -= verticalChunk;
            scroll -= scrollChunk;
        }
    }





    private static int boundInput(int movement,int capacity) {
        return Math.max(-capacity,Math.min(capacity,movement));
    }





    static boolean canMerge(PendingMouseReport tail,
                            MouseReportTransmissionController.Target target,
                            int buttons,boolean pan,long now) {
        return tail != null && !tail.edge && tail.target == target
                && tail.buttons == buttons && tail.pan == pan
                && !tail.expired(now) && now-tail.created <= MAXIMUM_MERGE_SPAN;
    }
}
