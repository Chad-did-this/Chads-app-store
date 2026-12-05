package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;
import android.widget.TextView;

public final class SettingsPage {

    final ApplicationPageWidgets widgets;
    final SettingsInputWidgets controls;
    private final GyroSettingsControls gyroControls;
    final MouseModeSettings settings;
    private final Runnable changed;
    private final Runnable back;
    private final Runnable test;
    private TextView diagnostics;
    private TextView timingView;

    public SettingsPage(ApplicationPageWidgets widgets, MouseModeSettings settings, Runnable changed,
                        Runnable back, Runnable test) {
        this.widgets = widgets;
        controls = new SettingsInputWidgets(widgets);
        gyroControls = new GyroSettingsControls(widgets, controls, settings, this::save);
        this.settings = settings;
        this.changed = changed;
        this.back = back;
        this.test = test;
    }

    public void show(String status, String timing) {
        LinearLayout root = widgets.page(false);
        root.addView(widgets.button("Back to Mouse", back));
        root.addView(widgets.label("Settings", 26));
        root.addView(widgets.button("Kill and Restart App", () -> AppProcessRestartActivity.request(widgets.activity())));
        gyroControls.addSensitivity(root);
        TrackpadSettingsControls.addSensitivity(this,root);
        gyroControls.addDirection(root);
        addReportRate(root);
        addTrackpadRate(root);
        gyroControls.addSensor(root);
        diagnostics = widgets.label(status, 13);
        root.addView(diagnostics);
        root.addView(widgets.button("Run 30-second Bluetooth movement test", test));
        root.addView(widgets.label("Last movement session — phone-side timing", 18));
        timingView = widgets.label(timing, 14);
        root.addView(timingView);
    }

    private void addReportRate(LinearLayout root) { GyroReportRateSettingsControls.addReportRate(this,root); }

    private void addTrackpadRate(LinearLayout root) { TrackpadSettingsControls.addTrackpadRate(this,root); }

    void save() {
        settings.save();
        changed.run();
    }

    public void showTiming(String timing) {
        if (timingView != null) timingView.setText(timing);
        showDiagnostics("Movement test finished.");
    }

    public void showDiagnostics(String status) {
        if (diagnostics != null) diagnostics.setText(status);
    }
}
