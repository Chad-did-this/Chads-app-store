package com.chad.laptopreplacement.screen;

final class ApplicationPageTransitions {
    static void showHome(ApplicationNavigationController owner) {
        owner.activeSession = false;
        owner.restoreMouseAfterConnection = false;
        owner.page = ApplicationNavigationController.Page.HOME;
        owner.connectionPending = false;
        owner.pauseAim();
        owner.clearPages();
        new HomePage(owner.widgets, () -> owner.startSession(false), () -> owner.startSession(true), owner.hasSaved.getAsBoolean(), owner.mouse.connected() ? owner::resumeSession : null).show();
    }





    static void clearPages(ApplicationNavigationController owner) {
        owner.motionTest.stop();
        owner.textPage.deactivate();
        if (owner.mousePage != null) owner.mousePage.deactivate();
        owner.connectionPage = null;
        owner.mousePage = null;
        owner.settingsPage = null;
    }





    static void showConnection(ApplicationNavigationController owner) {
        owner.page = ApplicationNavigationController.Page.CONNECTION;
        owner.pauseAim();
        owner.clearPages();
        owner.connectionPage = new ConnectionPage(owner.widgets, owner::endSession, owner::retryBluetooth, owner.discover, owner.choose,
                owner::cancelConnection);
        owner.connectionPage.show(owner.mouse.ready(), owner.connectionPending, owner.connectionStatus);
    }





    static void showModes(ApplicationNavigationController owner) {
        owner.page = ApplicationNavigationController.Page.MODE;
        owner.pauseAim();
        owner.clearPages();
        android.widget.LinearLayout root = owner.widgets.page(true);
        root.addView(owner.widgets.button("Relative Aim", () -> { owner.session.mode(true); owner.showMouse(); }));
        root.addView(owner.widgets.button("Trackpad", () -> { owner.session.mode(false); owner.showMouse(); }));
        root.addView(owner.widgets.button("Home", owner::showHome));
    }





    static void showText(ApplicationNavigationController owner, boolean history) {
        owner.page = ApplicationNavigationController.Page.TEXT;
        owner.pauseAim();
        owner.clearPages();
        owner.textPage.show(history);
    }





    static void showShortcuts(ApplicationNavigationController owner) {
        owner.page = ApplicationNavigationController.Page.SHORTCUTS;
        owner.pauseAim();
        owner.clearPages();
        new KeyboardShortcutsPage(owner.widgets, owner.mouse, owner::showMouse).show();
    }





    static void showMouse(ApplicationNavigationController owner) {
        if (!owner.mouse.connected()) {
            owner.restoreMouseAfterConnection = true;
            owner.showConnection();
            return;
        }

        owner.pauseAim();
        owner.clearPages();
        owner.page = ApplicationNavigationController.Page.MOUSE;
        owner.session.mousePage(true);
        owner.restoreMouseAfterConnection = false;
        owner.mousePage = new MouseControlPage(owner.widgets, owner.mouse,
                owner::setClutch, owner::showSettings, owner::showHome, owner::showModes,
                () -> owner.showText(false), () -> owner.showText(true), owner::showShortcuts, owner.session.relative(), owner.settings.trackpadSensitivity);
        owner.mouse.setReportRate(owner.selectedRate());
        owner.mouse.resetPerformance();
        owner.mousePage.show();
        if (owner.session.foreground() && owner.session.relative()) {
            owner.motionStatus = "Gyroscope: waiting for readings";
            owner.mousePage.showGyroStatus(owner.motionStatus);
            owner.gyro.start();
        }
        owner.updateAim();
    }





    static void showSettings(ApplicationNavigationController owner) {
        String timing = owner.mouse.performanceStatus();
        owner.page = ApplicationNavigationController.Page.SETTINGS;
        owner.pauseAim();
        owner.clearPages();
        owner.settingsPage = new SettingsPage(owner.widgets, owner.settings, owner::applySettings,
                owner::showMouse, owner::runMotionTest);
        owner.settingsPage.show(owner.motionStatus, timing);
    }





    static boolean back(ApplicationNavigationController owner) {
        if (owner.page == ApplicationNavigationController.Page.TEXT && owner.textPage.backFromHistory()) return true;

        if (owner.page == ApplicationNavigationController.Page.SETTINGS || owner.page == ApplicationNavigationController.Page.TEXT || owner.page == ApplicationNavigationController.Page.SHORTCUTS) {
            owner.showMouse();
            return true;
        }

        if (owner.page == ApplicationNavigationController.Page.CONNECTION) {
            owner.endSession();
            return true;
        }

        if (owner.page != ApplicationNavigationController.Page.HOME) {
            owner.showHome();
            return true;
        }

        return false;
    }
}
