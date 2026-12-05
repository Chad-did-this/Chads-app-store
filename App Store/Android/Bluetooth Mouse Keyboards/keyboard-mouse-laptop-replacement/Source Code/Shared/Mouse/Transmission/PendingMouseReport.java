package com.chad.laptopreplacement.transmission;

import java.util.concurrent.TimeUnit;

final class PendingMouseReport {
    private static final long MAX_MOTION_AGE = TimeUnit.MILLISECONDS.toNanos(120);
    final MouseReportTransmissionController.Target target;
    final int buttons;
    final boolean edge, pan;
    final long created;
    int x, y, wheel;
    long updated;
    long order;
    long firstRejectedButtonAttempt = Long.MIN_VALUE;

    PendingMouseReport(MouseReportTransmissionController.Target target, int buttons, int x, int y, int wheel, boolean edge) {
        this(target,buttons,x,y,wheel,edge,false);
    }


    PendingMouseReport(MouseReportTransmissionController.Target target,int buttons,int x,int y,int wheel,boolean edge,boolean pan) {
        this(target,buttons,x,y,wheel,edge,pan,System.nanoTime());
    }





    PendingMouseReport(MouseReportTransmissionController.Target target,
                       int buttons,int x,int y,int wheel,boolean edge,boolean pan,long timestamp) {
        this.target = target;
        this.buttons = buttons;
        this.x = x;
        this.y = y;
        this.wheel = wheel;
        this.edge = edge;
        this.pan = pan;
        created = updated = timestamp;
    }


    boolean expired(long now) {
        return !edge && now - created > MAX_MOTION_AGE;
    }


    boolean hasMovement() {
        return x != 0 || y != 0 || wheel != 0;
    }
}
