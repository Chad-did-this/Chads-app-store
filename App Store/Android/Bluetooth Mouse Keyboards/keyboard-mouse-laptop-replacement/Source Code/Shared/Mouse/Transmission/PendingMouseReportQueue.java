package com.chad.laptopreplacement.transmission;

final class PendingMouseReportQueue {
    static void enqueueReport(MouseReportTransmissionController owner,
                              int buttons,int x,int y,int wheel,boolean edge,boolean pan) {
        synchronized (owner.queueLock) {
            MouseReportTransmissionController.Target current = owner.target;
            if (owner.closed || current == null) return;

            owner.latestButtons = buttons;
            long now = System.nanoTime();
            if (!owner.scheduled && owner.queue.isEmpty() && owner.clock.delay(now) == 0) {
                owner.clock.reset(now);
            }

            if (edge) {
                owner.queue.addLast(new PendingMouseReport(current,buttons,x,y,wheel,true,pan,now));
            } else {
                if (pan) {
                    PendingMouseMovementAccumulator.append(owner,current,buttons,0,0,wheel,true,now);
                } else {
                    if (x != 0 || y != 0) {
                        PendingMouseMovementAccumulator.append(owner,current,buttons,x,y,0,false,now);
                    }
                    if (wheel != 0) {
                        PendingMouseMovementAccumulator.append(owner,current,buttons,0,0,wheel,false,now);
                    }
                }
            }

            PendingMouseReportBacklogLimit.trim(owner,now);

            if (owner.queue.size() > owner.MAX_QUEUE_REPORTS) {
                owner.resetGeneration++;
                owner.motionGeneration++;
                owner.stats.recovery();
                PendingMouseReportBacklogLimit.discardAll(owner);
                owner.queue.addLast(new PendingMouseReport(current,owner.latestButtons,0,0,0,true));
            }

            owner.schedule();
        }
    }
}
