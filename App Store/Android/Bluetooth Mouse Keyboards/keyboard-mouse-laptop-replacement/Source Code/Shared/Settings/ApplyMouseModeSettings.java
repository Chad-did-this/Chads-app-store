package com.chad.laptopreplacement.screen;

final class ApplyMouseModeSettings {
    static void applySettings(ApplicationNavigationController owner) {
        owner.motionTest.stop();
        owner.gyro.configure(owner.settings.sensitivity, owner.settings.deadZone, owner.settings.topEdge, owner.settings.invertX, owner.settings.invertY);
        owner.gyro.selectSource(owner.settings.sensorType);
        owner.mouse.setReportRate(owner.selectedRate());
    }





    static int selectedRate(ApplicationNavigationController owner) { return owner.session.relative() ? owner.settings.reportRate : owner.settings.trackpadRate; }
}
