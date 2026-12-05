package com.chad.gyromouse.screen;

final class MouseInputPageLifecycle {
    static void setClutch(AppNavigation owner, boolean held) {
        if (owner.page != AppNavigation.Page.MOUSE || !owner.session.foreground() || owner.mousePage == null) return;
        owner.session.clutch(held);
        owner.updateAim();
        if (owner.mousePage != null) owner.mousePage.showClutch(held);
    }





    static void updateAim(AppNavigation owner) {
        owner.session.connected(owner.mouse.connected());
        owner.gyro.enable(owner.session.aimEnabled());
    }





    static void pauseAim(AppNavigation owner) {
        owner.motionTest.stop();
        if (owner.mousePage != null) owner.mousePage.deactivate();
        owner.session.mousePage(false);
        owner.gyro.stop();
        owner.mouse.releaseMouse();
    }





    static void resumeSensors(AppNavigation owner) {
        owner.session.foreground(true);
        if (owner.page == AppNavigation.Page.MOUSE) owner.showMouse();
        else owner.updateAim();
    }





    static void suspendSensors(AppNavigation owner) {
        owner.session.foreground(false);
        owner.pauseAim();
        owner.mouse.cancelKeyboard();
    }





    static void close(AppNavigation owner) {
        owner.activeSession = false;
        owner.suspendSensors();
        owner.gyro.close();
        owner.motionTest.close();
    }
}
