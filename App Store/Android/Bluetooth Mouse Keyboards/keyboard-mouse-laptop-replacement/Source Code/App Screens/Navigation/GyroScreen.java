package com.chad.gyromouse.screen;

import android.app.Activity;
import android.content.SharedPreferences;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.motion.GyroAim;

public final class GyroScreen {
    private enum Page { HOME, CONNECTION, MOUSE, SETTINGS }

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
    private boolean foreground;
    private boolean clutch;
    private boolean activeSession;
    private boolean connectionPending;





    public GyroScreen(Activity activity, BluetoothMouse mouse, Runnable start, Runnable stop,
                      Runnable discover, Runnable choose, Runnable quickStart) {
        this.mouse = mouse;
        this.start = start;
        this.quickStart = quickStart;
        this.stop = stop;
        this.discover = discover;
        this.choose = choose;

        SharedPreferences preferences = activity.getSharedPreferences("aim_settings", 0);
        settings = new AimSettings(preferences);
        widgets = new ScreenWidgets(activity);
        gyro = new GyroAim(activity, mouse, this::showMotion);
        applySettings();
        showHome();
    }





    private void applySettings() {
        gyro.configure(settings.sensitivity, settings.deadZone, settings.topEdge, settings.invertX, settings.invertY);
        gyro.selectSource(settings.sensorType);
        mouse.setReportRate(settings.reportRate);
    }





    private void showHome() {
        activeSession = false;
        page = Page.HOME;
        connectionPending = false;
        pauseAim();
        gyro.stop();
        clearPages();
        new HomePage(widgets, () -> startSession(false), () -> startSession(true)).show();
    }





    private void startSession(boolean quick) {
        activeSession = true;
        connectionPending = true;
        connectionStatus = "Starting Bluetooth...";
        showConnection();
        if (quick) quickStart.run();
        else start.run();
    }





    private void endSession() {
        showHome();
        stop.run();
    }





    private void clearPages() {
        connectionPage = null;
        mousePage = null;
        settingsPage = null;
    }





    private void showConnection() {
        page = Page.CONNECTION;
        pauseAim();
        gyro.stop();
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





    private void showMouse() {
        if (!mouse.connected()) {
            showConnection();
            return;
        }

        page = Page.MOUSE;
        clutch = false;
        clearPages();
        mousePage = new MousePage(widgets, mouse,
                this::setClutch, this::showSettings, this::endSession);
        mousePage.show();
        if (foreground) gyro.start();
        updateAim();
    }





    private void showSettings() {
        page = Page.SETTINGS;
        pauseAim();
        clearPages();
        settingsPage = new SettingsPage(widgets, settings, this::applySettings,
                this::showMouse, () -> mouse.move(80, 0));
        settingsPage.show(motionStatus);
    }





    private void setClutch(boolean held) {
        clutch = held;
        updateAim();
        if (mousePage != null) mousePage.showClutch(held);
    }





    private void updateAim() {
        gyro.enable(foreground && page == Page.MOUSE && !clutch && mouse.connected());
    }





    public void pauseAim() {
        clutch = false;
        gyro.enable(false);
        mouse.release();
    }





    public void resumeSensors() {
        foreground = true;
        if (page == Page.MOUSE || page == Page.SETTINGS) gyro.start();
        updateAim();
        if (mousePage != null) mousePage.showClutch(false);
    }





    public void suspendSensors() {
        foreground = false;
        pauseAim();
        gyro.stop();
    }





    public void close() {
        activeSession = false;
        suspendSensors();
    }





    public boolean back() {
        if (page == Page.SETTINGS) {
            showMouse();
            return true;
        }

        if (page != Page.HOME) {
            endSession();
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
        if (!activeSession) return;

        if (mouse.connected()) {
            connectionPending = false;
            if (page == Page.CONNECTION) showMouse();
            return;
        }

        if (page != Page.CONNECTION) {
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
