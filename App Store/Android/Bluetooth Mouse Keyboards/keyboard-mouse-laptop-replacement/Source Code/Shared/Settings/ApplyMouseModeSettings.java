package com.chad.gyromouse.screen;

final class ApplyMouseModeSettings {
    static void applySettings(AppNavigation owner) {
        owner.motionTest.stop();
        owner.gyro.configure(owner.settings.sensitivity, owner.settings.deadZone, owner.settings.topEdge, owner.settings.invertX, owner.settings.invertY);
        owner.gyro.selectSource(owner.settings.sensorType);
        owner.mouse.setReportRate(owner.selectedRate());
    }





    static int selectedRate(AppNavigation owner) { return owner.session.relative() ? owner.settings.reportRate : owner.settings.trackpadRate; }
}
