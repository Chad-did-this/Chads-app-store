package com.chad.gyromouse.transmission;

final class PendingMouseReportQueue {
    static void enqueueReport(MouseOutput owner,int buttons,int x,int y,int wheel,boolean edge,boolean pan) {
        synchronized (owner.queueLock) {
            MouseOutput.Target current = owner.target;
            if (owner.closed || current == null) return;

            owner.latestButtons = buttons;
            long now = System.nanoTime();
            if (!owner.scheduled && owner.queue.isEmpty() && owner.clock.delay(now) == 0) owner.clock.reset(now);
            PendingMouseReport tail = owner.queue.peekLast();

            if (tail != null && tail.expired(now)) {
                owner.queue.removeLast();
                owner.stats.dropped(1);
                tail = owner.queue.peekLast();
            }

            if (!edge && MovementAccumulator.canMerge(tail, current, buttons, now, pan)) {
                MovementAccumulator.add(tail, x, y, wheel, now);
            } else {
                owner.queue.addLast(new PendingMouseReport(current, buttons,
                        edge ? x : MovementAccumulator.bounded(0, x),
                        edge ? y : MovementAccumulator.bounded(0, y),
                        edge ? wheel : MovementAccumulator.bounded(0, wheel), edge, pan));
            }

            if (owner.queue.size() > owner.MAX_QUEUE_REPORTS) {
                owner.resetGeneration++;
                owner.motionGeneration++;
                owner.stats.dropped(owner.queue.size());
                owner.stats.recovery();
                owner.queue.clear();
                owner.queue.addLast(new PendingMouseReport(current,owner.latestButtons,0,0,0,true));
            }
            owner.schedule();
        }
    }
}
