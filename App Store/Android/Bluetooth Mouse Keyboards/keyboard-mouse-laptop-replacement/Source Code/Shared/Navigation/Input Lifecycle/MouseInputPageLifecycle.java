package com.chad.laptopreplacement.screen;

final class MouseInputPageLifecycle {
    static void setClutch(ApplicationNavigationController owner, boolean held) {
        if (owner.page != ApplicationNavigationController.Page.MOUSE || !owner.session.foreground() || owner.mousePage == null) return;
        owner.session.clutch(held);
        owner.updateAim();
        if (owner.mousePage != null) owner.mousePage.showClutch(held);
    }





    static void updateAim(ApplicationNavigationController owner) {
        owner.session.connected(owner.mouse.connected());
        owner.gyro.enable(owner.session.aimEnabled());
    }





    static void pauseAim(ApplicationNavigationController owner) {
        owner.motionTest.stop();
        if (owner.mousePage != null) owner.mousePage.deactivate();
        owner.session.mousePage(false);
        owner.gyro.stop();
        owner.mouse.releaseMouse();
    }





    static void resumeSensors(ApplicationNavigationController owner) {
        owner.session.foreground(true);
        if (owner.page == ApplicationNavigationController.Page.MOUSE) owner.showMouse();
        else {
            if (owner.page == ApplicationNavigationController.Page.TEXT) owner.textPage.resume();
            owner.updateAim();
        }
    }





    static void suspendSensors(ApplicationNavigationController owner) {
        owner.session.foreground(false);
        owner.textPage.suspend();
        owner.pauseAim();
        owner.mouse.cancelKeyboard();
    }





    static void close(ApplicationNavigationController owner) {
        owner.activeSession = false;
        owner.suspendSensors();
        owner.textPage.deactivate();
        owner.gyro.close();
        owner.motionTest.close();
    }
}
