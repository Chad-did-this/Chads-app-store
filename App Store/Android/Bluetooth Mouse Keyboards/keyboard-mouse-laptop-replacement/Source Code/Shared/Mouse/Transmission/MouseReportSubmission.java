package com.chad.laptopreplacement.transmission;

final class MouseReportSubmission {
    static boolean submit(MouseReportTransmissionController.Target target, int buttons, int x, int y, int wheel) {
        try {
            return target != null && target.send(buttons,x,y,wheel);
        } catch (RuntimeException ignored) {
            return false;
        }
    }
    static boolean submitPan(MouseReportTransmissionController.Target target,int ticks) {
        try { return target.sendPan(ticks); }
        catch(RuntimeException failure) { return false; }
    }
}
