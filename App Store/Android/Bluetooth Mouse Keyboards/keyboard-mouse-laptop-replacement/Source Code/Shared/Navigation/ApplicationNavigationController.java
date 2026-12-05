package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.content.SharedPreferences;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.motion.GyroMotionController;

public final class ApplicationNavigationController {
    enum Page { HOME, CONNECTION, MODE, MOUSE, SETTINGS, TEXT, SHORTCUTS }

    final BluetoothMouseAndKeyboardController mouse;
    final GyroMotionController gyro;
    final MouseModeSettings settings;
    final Runnable start;
    final Runnable quickStart;
    final Runnable stop;
    final Runnable discover;
    final Runnable choose;
    final ApplicationPageWidgets widgets;

    Page page = Page.HOME;
    String connectionStatus = "";
    String motionStatus = "Waiting for sensor readings";
    ConnectionPage connectionPage;
    MouseControlPage mousePage;
    SettingsPage settingsPage;
    final MouseModeSessionState session = new MouseModeSessionState();
    boolean activeSession;
    boolean connectionPending;
    boolean restoreMouseAfterConnection;
    final java.util.function.BooleanSupplier hasSaved;
    final VoiceAndTextEntryPage textPage;
    final SustainedBluetoothMovementDiagnostic motionTest;

    public ApplicationNavigationController(Activity activity, BluetoothMouseAndKeyboardController mouse, Runnable start, Runnable stop,
                      Runnable discover, Runnable choose, Runnable quickStart, java.util.function.BooleanSupplier hasSaved) {
        this.mouse = mouse;
        this.start = start;
        this.quickStart = quickStart;
        this.stop = stop;
        this.discover = discover;
        this.choose = choose;
        this.hasSaved = hasSaved;

        SharedPreferences preferences = activity.getSharedPreferences("aim_settings", 0);
        settings = new MouseModeSettings(preferences);
        widgets = new ApplicationPageWidgets(activity);
        motionTest = new SustainedBluetoothMovementDiagnostic(mouse);
        textPage = new VoiceAndTextEntryPage(widgets, mouse, this::showMouse);
        gyro = new GyroMotionController(activity, mouse, this::showMotion);
        applySettings();
        showHome();
    }

    void applySettings() { ApplyMouseModeSettings.applySettings(this); }

    int selectedRate() { return ApplyMouseModeSettings.selectedRate(this); }

    void showHome() { ApplicationPageTransitions.showHome(this); }

    void startSession(boolean quick) { ConnectionSessionNavigation.startSession(this,quick); }

    void endSession() { ConnectionSessionNavigation.endSession(this); }

    void clearPages() { ApplicationPageTransitions.clearPages(this); }

    void showConnection() { ApplicationPageTransitions.showConnection(this); }

    void retryBluetooth() { ConnectionSessionNavigation.retryBluetooth(this); }

    void cancelConnection() { ConnectionSessionNavigation.cancelConnection(this); }

    void resumeSession() { ConnectionSessionNavigation.resumeSession(this); }

    void showModes() { ApplicationPageTransitions.showModes(this); }

    void showText(boolean history) { ApplicationPageTransitions.showText(this,history); }

    void showShortcuts() { ApplicationPageTransitions.showShortcuts(this); }

    void showMouse() { ApplicationPageTransitions.showMouse(this); }

    void showSettings() { ApplicationPageTransitions.showSettings(this); }

    void runMotionTest() { MovementTestPageController.runMotionTest(this); }

    void setClutch(boolean held) { MouseInputPageLifecycle.setClutch(this,held); }

    void updateAim() { MouseInputPageLifecycle.updateAim(this); }

    public void pauseAim() { MouseInputPageLifecycle.pauseAim(this); }

    public void resumeSensors() { MouseInputPageLifecycle.resumeSensors(this); }

    public void suspendSensors() { MouseInputPageLifecycle.suspendSensors(this); }

    public void close() { MouseInputPageLifecycle.close(this); }

    public boolean back() { return ApplicationPageTransitions.back(this); }

    void showMotion(String message) { MovementTestPageController.showMotion(this,message); }

    public void showStatus(String message) { ConnectionSessionNavigation.showStatus(this,message); }
}
