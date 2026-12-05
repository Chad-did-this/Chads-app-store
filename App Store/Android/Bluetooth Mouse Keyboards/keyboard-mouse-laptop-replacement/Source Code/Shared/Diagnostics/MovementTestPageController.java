package com.chad.laptopreplacement.screen;

final class MovementTestPageController {
    static void runMotionTest(ApplicationNavigationController owner) {
        if (owner.settingsPage == null || !owner.mouse.connected()) return;
        owner.settingsPage.showDiagnostics("Testing fixed motion for 30 seconds at "+owner.selectedRate()+" Hz. Watch for lag after the first few seconds.");
        owner.mouse.setReportRate(owner.selectedRate());
        owner.motionTest.start(owner.selectedRate(), result -> {
            if (owner.settingsPage != null) owner.settingsPage.showTiming(result);
        });
    }





    static void showMotion(ApplicationNavigationController owner, String message) {
        owner.motionStatus = message;
        if (owner.mousePage != null) owner.mousePage.showGyroStatus(message);
        if (owner.settingsPage != null) owner.settingsPage.showDiagnostics(message);
    }
}
