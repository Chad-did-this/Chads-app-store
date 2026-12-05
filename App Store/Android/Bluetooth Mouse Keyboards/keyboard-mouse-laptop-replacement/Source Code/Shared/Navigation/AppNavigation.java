package com.chad.gyromouse.screen;

import android.app.Activity;
import android.content.SharedPreferences;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.motion.GyroAim;

public final class AppNavigation {
    private enum Page { HOME, CONNECTION, MODE, MOUSE, SETTINGS, TEXT, SHORTCUTS }

    private final BluetoothMouse mouse;
    private final GyroAim gyro;
    private final AimSettings settings;
    private final Runnable start;
    private final Runnable quickStart;
    private final Runnable stop;
    private final Runnable discover;
    private final Runnable choose;
    private final ScreenWidgets widgets;

    private Page page = Page.HOME;
    private String connectionStatus = "";
    private String motionStatus = "Waiting for sensor readings";
    private ConnectionPage connectionPage;
    private MousePage mousePage;
    private SettingsPage settingsPage;
    private final SessionLifecycle session = new SessionLifecycle();
    private boolean activeSession;
    private boolean connectionPending;
    private boolean restoreMouseAfterConnection;
    private final java.util.function.BooleanSupplier hasSaved;
    private final TextPage textPage;
    private final ConstantMotionTest motionTest;





    public AppNavigation(Activity activity, BluetoothMouse mouse, Runnable start, Runnable stop,
                      Runnable discover, Runnable choose, Runnable quickStart, java.util.function.BooleanSupplier hasSaved) {
        this.mouse = mouse;
        this.start = start;
        this.quickStart = quickStart;
        this.stop = stop;
        this.discover = discover;
        this.choose = choose;
        this.hasSaved = hasSaved;

        SharedPreferences preferences = activity.getSharedPreferences("aim_settings", 0);
        settings = new AimSettings(preferences);
        widgets = new ScreenWidgets(activity);
        motionTest = new ConstantMotionTest(mouse);
        textPage = new TextPage(widgets, mouse, this::showMouse);
        gyro = new GyroAim(activity, mouse, this::showMotion);
        applySettings();
        showHome();
    }





    private void applySettings() {
        motionTest.stop();
        gyro.configure(settings.sensitivity, settings.deadZone, settings.topEdge, settings.invertX, settings.invertY);
        gyro.selectSource(settings.sensorType);
        mouse.setReportRate(selectedRate());
    }





    private int selectedRate() { return session.relative() ? settings.reportRate : settings.trackpadRate; }



    private void showHome() {
        activeSession = false;
        restoreMouseAfterConnection = false;
        page = Page.HOME;
        connectionPending = false;
        pauseAim();
        clearPages();
        new HomePage(widgets, () -> startSession(false), () -> startSession(true), hasSaved.getAsBoolean(), mouse.connected() ? this::resumeSession : null).show();
    }





    private void startSession(boolean quick) {
        if (!quick && mouse.connected()) stop.run();
        activeSession = true;
        restoreMouseAfterConnection = false;
        connectionPending = true;
        connectionStatus = "Starting Bluetooth...";
        showConnection();
        if (quick && mouse.connected()) showModes();
        else if (quick) quickStart.run();
        else start.run();
    }





    private void endSession() {
        showHome();
        stop.run();
    }





    private void clearPages() {
        motionTest.stop();
        if (mousePage != null) mousePage.deactivate();
        connectionPage = null;
        mousePage = null;
        settingsPage = null;
    }





    private void showConnection() {
        page = Page.CONNECTION;
        pauseAim();
        clearPages();
        connectionPage = new ConnectionPage(widgets, this::endSession, this::retryBluetooth, discover, choose,
                this::cancelConnection);
        connectionPage.show(mouse.ready(), connectionPending, connectionStatus);
    }





    private void retryBluetooth() {
        connectionPending = true;
        connectionStatus = "Starting Bluetooth...";
        showConnection();
        start.run();
    }





    private void cancelConnection() {
        connectionPending = false;
        connectionStatus = "Connection canceled";
        stop.run();
        if (activeSession && page == Page.CONNECTION) showConnection();
    }





    private void resumeSession() {
        activeSession = true;
        showMouse();
    }




    private void showModes() {
        page = Page.MODE;
        pauseAim();
        clearPages();
        android.widget.LinearLayout root = widgets.page(true);
        root.addView(widgets.button("Relative Aim", () -> { session.mode(true); showMouse(); }));
        root.addView(widgets.button("Trackpad", () -> { session.mode(false); showMouse(); }));
        root.addView(widgets.button("Home", this::showHome));
    }




    private void showText(boolean history) {
        page = Page.TEXT;
        pauseAim();
        clearPages();
        textPage.show(history);
    }




    private void showShortcuts() {
        page = Page.SHORTCUTS;
        pauseAim();
        clearPages();
        new ShortcutPage(widgets, mouse, this::showMouse).show();
    }




    private void showMouse() {
        if (!mouse.connected()) {
            restoreMouseAfterConnection = true;
            showConnection();
            return;
        }

        pauseAim();
        clearPages();
        page = Page.MOUSE;
        session.mousePage(true);
        restoreMouseAfterConnection = false;
        mousePage = new MousePage(widgets, mouse,
                this::setClutch, this::showSettings, this::showHome, this::showModes,
                () -> showText(false), () -> showText(true), this::showShortcuts, session.relative(), settings.trackpadSensitivity);
        mouse.setReportRate(selectedRate());
        mouse.resetPerformance();
        mousePage.show();
        if (session.foreground() && session.relative()) gyro.start();
        updateAim();
    }





    private void showSettings() {
        String timing = mouse.performanceStatus();
        page = Page.SETTINGS;
        pauseAim();
        clearPages();
        settingsPage = new SettingsPage(widgets, settings, this::applySettings,
                this::showMouse, this::runMotionTest);
        settingsPage.show(motionStatus, timing);
    }





    private void runMotionTest() {
        if (settingsPage == null || !mouse.connected()) return;
        settingsPage.showDiagnostics("Testing fixed motion for 30 seconds at "+selectedRate()+" Hz. Watch for lag after the first few seconds.");
        mouse.setReportRate(selectedRate());
        motionTest.start(selectedRate(), result -> {
            if (settingsPage != null) settingsPage.showTiming(result);
        });
    }



    private void setClutch(boolean held) {
        if (page != Page.MOUSE || !session.foreground() || mousePage == null) return;
        session.clutch(held);
        updateAim();
        if (mousePage != null) mousePage.showClutch(held);
    }





    private void updateAim() {
        session.connected(mouse.connected());
        gyro.enable(session.aimEnabled());
    }





    public void pauseAim() {
        motionTest.stop();
        if (mousePage != null) mousePage.deactivate();
        session.mousePage(false);
        gyro.stop();
        mouse.releaseMouse();
    }





    public void resumeSensors() {
        session.foreground(true);
        if (page == Page.MOUSE) showMouse();
        else updateAim();
    }





    public void suspendSensors() {
        session.foreground(false);
        pauseAim();
        mouse.cancelKeyboard();
    }





    public void close() {
        activeSession = false;
        suspendSensors();
        gyro.close();
        motionTest.close();
    }





    public boolean back() {
        if (page == Page.SETTINGS || page == Page.TEXT || page == Page.SHORTCUTS) {
            showMouse();
            return true;
        }

        if (page == Page.CONNECTION) {
            endSession();
            return true;
        }

        if (page != Page.HOME) {
            showHome();
            return true;
        }

        return false;
    }





    private void showMotion(String message) {
        motionStatus = message;
        if (settingsPage != null) settingsPage.showDiagnostics(message);
    }





    public void showStatus(String message) {
        connectionStatus = message;
        if (!activeSession) {
            if (page == Page.HOME && session.foreground()) showHome();
            return;
        }

        if (mouse.connected()) {
            connectionPending = false;
            if (page == Page.CONNECTION) {
                if (restoreMouseAfterConnection) showMouse(); else showModes();
            }
            return;
        }

        if (page != Page.CONNECTION) {
            restoreMouseAfterConnection = page != Page.MODE;
            connectionPending = false;
            showConnection();
            return;
        }

        connectionPending = message.startsWith("Starting Bluetooth") || message.startsWith("Connecting")
                || message.startsWith("Discoverable");
        if (connectionPage != null) {
            connectionPage.show(mouse.ready(), connectionPending, connectionStatus);
        }
    }
}
