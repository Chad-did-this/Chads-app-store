package com.chad.gyromouse.transmission;

final class ReportSender {
    static boolean submit(MouseOutput.Target target, int buttons, int x, int y, int wheel) {
        try {
            return target != null && target.send(buttons,x,y,wheel);
        } catch (RuntimeException ignored) {
            return false;
        }
    }
    static boolean submitPan(MouseOutput.Target target,int ticks) {
        try { return target.sendPan(ticks); }
        catch(RuntimeException failure) { return false; }
    }
}
