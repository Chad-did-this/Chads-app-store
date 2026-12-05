package com.chad.gyromouse.screen;

final class ApplicationPageTransitions {
    static void showHome(AppNavigation owner) {
        owner.activeSession = false;
        owner.restoreMouseAfterConnection = false;
        owner.page = AppNavigation.Page.HOME;
        owner.connectionPending = false;
        owner.pauseAim();
        owner.clearPages();
        new HomePage(owner.widgets, () -> owner.startSession(false), () -> owner.startSession(true), owner.hasSaved.getAsBoolean(), owner.mouse.connected() ? owner::resumeSession : null).show();
    }





    static void clearPages(AppNavigation owner) {
        owner.motionTest.stop();
        if (owner.mousePage != null) owner.mousePage.deactivate();
        owner.connectionPage = null;
        owner.mousePage = null;
        owner.settingsPage = null;
    }





    static void showConnection(AppNavigation owner) {
        owner.page = AppNavigation.Page.CONNECTION;
        owner.pauseAim();
        owner.clearPages();
        owner.connectionPage = new ConnectionPage(owner.widgets, owner::endSession, owner::retryBluetooth, owner.discover, owner.choose,
                owner::cancelConnection);
        owner.connectionPage.show(owner.mouse.ready(), owner.connectionPending, owner.connectionStatus);
    }





    static void showModes(AppNavigation owner) {
        owner.page = AppNavigation.Page.MODE;
        owner.pauseAim();
        owner.clearPages();
        android.widget.LinearLayout root = owner.widgets.page(true);
        root.addView(owner.widgets.button("Relative Aim", () -> { owner.session.mode(true); owner.showMouse(); }));
        root.addView(owner.widgets.button("Trackpad", () -> { owner.session.mode(false); owner.showMouse(); }));
        root.addView(owner.widgets.button("Home", owner::showHome));
    }





    static void showText(AppNavigation owner, boolean history) {
        owner.page = AppNavigation.Page.TEXT;
        owner.pauseAim();
        owner.clearPages();
        owner.textPage.show(history);
    }





    static void showShortcuts(AppNavigation owner) {
        owner.page = AppNavigation.Page.SHORTCUTS;
        owner.pauseAim();
        owner.clearPages();
        new ShortcutPage(owner.widgets, owner.mouse, owner::showMouse).show();
    }





    static void showMouse(AppNavigation owner) {
        if (!owner.mouse.connected()) {
            owner.restoreMouseAfterConnection = true;
            owner.showConnection();
            return;
        }

        owner.pauseAim();
        owner.clearPages();
        owner.page = AppNavigation.Page.MOUSE;
        owner.session.mousePage(true);
        owner.restoreMouseAfterConnection = false;
        owner.mousePage = new MousePage(owner.widgets, owner.mouse,
                owner::setClutch, owner::showSettings, owner::showHome, owner::showModes,
                () -> owner.showText(false), () -> owner.showText(true), owner::showShortcuts, owner.session.relative(), owner.settings.trackpadSensitivity);
        owner.mouse.setReportRate(owner.selectedRate());
        owner.mouse.resetPerformance();
        owner.mousePage.show();
        if (owner.session.foreground() && owner.session.relative()) owner.gyro.start();
        owner.updateAim();
    }





    static void showSettings(AppNavigation owner) {
        String timing = owner.mouse.performanceStatus();
        owner.page = AppNavigation.Page.SETTINGS;
        owner.pauseAim();
        owner.clearPages();
        owner.settingsPage = new SettingsPage(owner.widgets, owner.settings, owner::applySettings,
                owner::showMouse, owner::runMotionTest);
        owner.settingsPage.show(owner.motionStatus, timing);
    }





    static boolean back(AppNavigation owner) {
        if (owner.page == AppNavigation.Page.SETTINGS || owner.page == AppNavigation.Page.TEXT || owner.page == AppNavigation.Page.SHORTCUTS) {
            owner.showMouse();
            return true;
        }

        if (owner.page == AppNavigation.Page.CONNECTION) {
            owner.endSession();
            return true;
        }

        if (owner.page != AppNavigation.Page.HOME) {
            owner.showHome();
            return true;
        }

        return false;
    }
}
