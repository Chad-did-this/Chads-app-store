package com.chad.gyromouse.screen;

import android.app.Activity;
import android.content.SharedPreferences;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.motion.GyroAim;

public final class GyroScreen {

    private final BluetoothMouse mouse;
    private final GyroAim gyro;
    private final AimSettings settings;
    private final Runnable start;
    private final Runnable stop;
    private final Runnable discover;
    private final Runnable choose;
    private final ScreenWidgets widgets;

    private final ScreenState state = new ScreenState();
    private String connectionStatus = "";
    private String motionStatus = "Waiting for sensor readings";
    private ConnectionPage connectionPage;
    private MousePage mousePage;
    private SettingsPage settingsPage;





    public GyroScreen(Activity activity, BluetoothMouse mouse, Runnable start, Runnable stop,
                      Runnable discover, Runnable choose) {
        this.mouse = mouse;
        this.start = start;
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
        gyro.setContinuous(settings.continuous);
        gyro.selectSource(settings.sensorType);
        mouse.setReportRate(settings.reportRate);
    }





    private void showHome() {
        state.activeSession = false;
        state.page = ScreenState.Page.HOME;
        state.connectionPending = false;
        pauseAim();
        gyro.stop();
        clearPages();
        new HomePage(widgets, this::startSession).show();
    }





    private void startSession() {
        state.activeSession = true;
        state.connectionPending = true;
        connectionStatus = "Starting Bluetooth...";
        showConnection();
        start.run();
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
        state.page = ScreenState.Page.CONNECTION;
        pauseAim();
        gyro.stop();
        clearPages();
        connectionPage = new ConnectionPage(widgets, this::endSession, this::retryBluetooth, discover, choose,
                this::cancelConnection);
        connectionPage.show(mouse.ready(), state.connectionPending, connectionStatus);
    }





    private void retryBluetooth() {
        state.connectionPending = true;
        connectionStatus = "Starting Bluetooth...";
        showConnection();
        start.run();
    }





    private void cancelConnection() {
        state.connectionPending = false;
        connectionStatus = "Connection canceled";
        stop.run();
        if (state.activeSession && state.page == ScreenState.Page.CONNECTION) showConnection();
    }





    private void showMouse() {
        if (!mouse.connected()) {
            showConnection();
            return;
        }

        state.page = ScreenState.Page.MOUSE;
        state.clutch = false;
        clearPages();
        mousePage = new MousePage(widgets, mouse, settings.continuous,
                this::setClutch, this::recenter, this::showSettings, this::endSession);
        mousePage.show();
        if (state.foreground) gyro.start();
        updateAim();
    }





    private void showSettings() {
        state.page = ScreenState.Page.SETTINGS;
        pauseAim();
        clearPages();
        settingsPage = new SettingsPage(widgets, settings, this::applySettings,
                this::showMouse, () -> mouse.move(80, 0));
        settingsPage.show(motionStatus);
    }





    private void setClutch(boolean held) {
        state.clutch = held;
        updateAim();
        if (mousePage != null) mousePage.showClutch(held);
    }





    private void recenter() {
        updateAim();
    }





    private void updateAim() {
        gyro.enable(state.foreground && state.page == ScreenState.Page.MOUSE && !state.clutch && mouse.connected());
    }





    public void pauseAim() {
        state.clutch = false;
        gyro.enable(false);
        mouse.release();
    }





    public void resumeSensors() {
        state.foreground = true;
        if (state.page == ScreenState.Page.MOUSE || state.page == ScreenState.Page.SETTINGS) gyro.start();
        updateAim();
        if (mousePage != null) mousePage.showClutch(false);
    }





    public void suspendSensors() {
        state.foreground = false;
        pauseAim();
        gyro.stop();
    }





    public void close() {
        state.activeSession = false;
        suspendSensors();
    }





    public boolean back() {
        if (state.page == ScreenState.Page.SETTINGS) {
            showMouse();
            return true;
        }

        if (state.page != ScreenState.Page.HOME) {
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
        if (!state.activeSession) return;

        if (mouse.connected()) {
            state.connectionPending = false;
            if (state.page == ScreenState.Page.CONNECTION) showMouse();
            return;
        }

        if (state.page != ScreenState.Page.CONNECTION) {
            state.connectionPending = false;
            showConnection();
            return;
        }

        state.connectionPending = message.startsWith("Starting Bluetooth") || message.startsWith("Connecting")
                || message.startsWith("Discoverable");
        if (connectionPage != null) {
            connectionPage.show(mouse.ready(), state.connectionPending, connectionStatus);
        }
    }
}

