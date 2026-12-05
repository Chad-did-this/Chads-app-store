package com.chad.gyromouse.screen;

import android.widget.LinearLayout;
import android.widget.TextView;

public final class SettingsPage {

    private final ScreenWidgets widgets;
    private final SettingWidgets controls;
    private final GyroSettingsControls gyroControls;
    private final AimSettings settings;
    private final Runnable changed;
    private final Runnable back;
    private final Runnable test;
    private TextView diagnostics;
    private TextView timingView;





    public SettingsPage(ScreenWidgets widgets, AimSettings settings, Runnable changed,
                        Runnable back, Runnable test) {
        this.widgets = widgets;
        controls = new SettingWidgets(widgets);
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
        gyroControls.addSensitivity(root);
        controls.slider(root, "Trackpad sensitivity", 47, Math.round(settings.trackpadSensitivity*10)-3, value -> {
            settings.trackpadSensitivity=(value+3)/10f;
            save();
        });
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





    private void addReportRate(LinearLayout root) {
        root.addView(widgets.label("Gyro Bluetooth report rate", 18));
        int[] values = {60, 90, 120, 140, 160, 180, 200, 220, 240};
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) labels[i] = values[i] + " Hz";

        controls.choose(root, labels, values, settings.reportRate, value -> {
            if (settings.reportRate == value) return;
            settings.reportRate = value;
            save();
        });
    }





    private void addTrackpadRate(LinearLayout root) {
        root.addView(widgets.label("Trackpad Bluetooth report rate (start at 60 Hz)",18));
        int[] rates={30,60,90,120,140,160,180,200,220,240};
        String[] labels=new String[rates.length];
        for(int i=0;i<rates.length;i++) labels[i]=rates[i]+" Hz";
        controls.choose(root,labels,rates,settings.trackpadRate,value->{
            if(settings.trackpadRate==value) return;
            settings.trackpadRate=value;
            save();
        });
    }



    private void save() {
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
