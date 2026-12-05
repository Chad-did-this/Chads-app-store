package com.chad.laptopreplacement.screen;

final class ConnectionSessionNavigation {
    static void startSession(ApplicationNavigationController owner, boolean quick) {
        if (!quick && owner.mouse.connected()) owner.stop.run();
        owner.activeSession = true;
        owner.restoreMouseAfterConnection = false;
        owner.connectionPending = true;
        owner.connectionStatus = "Starting Bluetooth...";
        owner.showConnection();
        if (quick && owner.mouse.connected()) owner.showModes();
        else if (quick) owner.quickStart.run();
        else owner.start.run();
    }





    static void endSession(ApplicationNavigationController owner) {
        owner.showHome();
        owner.stop.run();
    }





    static void retryBluetooth(ApplicationNavigationController owner) {
        owner.connectionPending = true;
        owner.connectionStatus = "Starting Bluetooth...";
        owner.showConnection();
        owner.start.run();
    }





    static void cancelConnection(ApplicationNavigationController owner) {
        owner.connectionPending = false;
        owner.connectionStatus = "Connection canceled";
        owner.stop.run();
        if (owner.activeSession && owner.page == ApplicationNavigationController.Page.CONNECTION) owner.showConnection();
    }





    static void resumeSession(ApplicationNavigationController owner) {
        owner.activeSession = true;
        owner.showMouse();
    }





    static void showStatus(ApplicationNavigationController owner, String message) {
        owner.connectionStatus = message;
        if (!owner.activeSession) {
            if (owner.page == ApplicationNavigationController.Page.HOME && owner.session.foreground()) owner.showHome();
            return;
        }

        if (owner.mouse.connected()) {
            owner.connectionPending = false;
            if (owner.page == ApplicationNavigationController.Page.CONNECTION) {
                if (owner.restoreMouseAfterConnection) owner.showMouse(); else owner.showModes();
            }
            return;
        }

        if (owner.page != ApplicationNavigationController.Page.CONNECTION) {
            owner.restoreMouseAfterConnection = owner.page != ApplicationNavigationController.Page.MODE;
            owner.connectionPending = false;
            owner.showConnection();
            return;
        }

        owner.connectionPending = message.startsWith("Starting Bluetooth") || message.startsWith("Connecting")
                || message.startsWith("Discoverable");
        if (owner.connectionPage != null) {
            owner.connectionPage.show(owner.mouse.ready(), owner.connectionPending, owner.connectionStatus);
        }
    }
}
