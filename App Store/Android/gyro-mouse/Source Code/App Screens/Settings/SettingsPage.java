package com.chad.gyromouse.screen;

import android.hardware.Sensor;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

public final class SettingsPage {
    private interface Choice { void changed(int value); }
    private interface Toggle { void changed(boolean value); }

    private final ScreenWidgets widgets;
    private final AimSettings settings;
    private final Runnable changed;
    private final Runnable back;
    private final Runnable test;
    private TextView diagnostics;





    public SettingsPage(ScreenWidgets widgets, AimSettings settings, Runnable changed,
                        Runnable back, Runnable test) {
        this.widgets = widgets;
        this.settings = settings;
        this.changed = changed;
        this.back = back;
        this.test = test;
    }





    public void show(String status) {
        LinearLayout root = widgets.page(false);
        root.addView(widgets.button("Back to Mouse", back));
        root.addView(widgets.label("Settings", 26));
        addMode(root);
        addSensitivity(root);
        addDirection(root);
        addReportRate(root);
        addSensor(root);
        diagnostics = widgets.label(status, 13);
        root.addView(diagnostics);
        root.addView(widgets.button("Test cursor movement", test));
    }





    private void addMode(LinearLayout root) {
        root.addView(widgets.label("Gyro mode", 18));
        choose(root, new String[]{"Relative Aim", "Continuous Turn"},
                new int[]{0, 1}, settings.continuous ? 1 : 0, value -> {
                    if (settings.continuous == (value == 1)) return;
                    settings.continuous = value == 1;
                    save();
                });

        root.addView(widgets.label("Relative: turn to move, hold reposition to lift the virtual mouse. Continuous: tilt away from neutral to keep turning; return to neutral to stop.", 14));
    }





    private void addSensitivity(LinearLayout root) {
        slider(root, "Sensitivity", 2800, (int) settings.sensitivity - 200, value -> {
            settings.sensitivity = value + 200;
            save();
        });

        slider(root, "Steady-hand dead zone", 60, (int) (settings.deadZone * 1000), value -> {
            settings.deadZone = value / 1000.0;
            save();
        });
    }





    private void addDirection(LinearLayout root) {
        toggle(root, "Aim with top edge", settings.topEdge, value -> {
            settings.topEdge = value;
            save();
        });

        toggle(root, "Invert horizontal", settings.invertX, value -> {
            settings.invertX = value;
            save();
        });

        toggle(root, "Invert vertical", settings.invertY, value -> {
            settings.invertY = value;
            save();
        });
    }





    private void addReportRate(LinearLayout root) {
        root.addView(widgets.label("Bluetooth report rate", 18));
        int[] values = {60, 90, 120, 140, 160, 180, 200, 220, 240};
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) labels[i] = values[i] + " Hz";

        choose(root, labels, values, settings.reportRate, value -> {
            if (settings.reportRate == value) return;
            settings.reportRate = value;
            save();
        });
    }





    private void addSensor(LinearLayout root) {
        root.addView(widgets.label("Motion sensor", 18));

        int[] types = {-1, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
                Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR,
                Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER};

        String[] labels = {"Automatic", "Gyroscope", "Raw gyroscope", "Game rotation",
                "Rotation vector", "Gravity (tilt only)", "Accelerometer (tilt only)"};

        choose(root, labels, types, settings.sensorType, value -> {
            if (settings.sensorType == value) return;
            settings.sensorType = value;
            save();
        });
    }





    private void choose(LinearLayout root, String[] labels, int[] values, int current, Choice choice) {
        Spinner spinner = new Spinner(widgets.activity());
        spinner.setAdapter(new ArrayAdapter<>(widgets.activity(), android.R.layout.simple_spinner_dropdown_item, labels));
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) spinner.setSelection(i);
        }

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                choice.changed(values[position]);
            }

            public void onNothingSelected(AdapterView<?> parent) {}
        });

        root.addView(spinner);
    }





    private void slider(LinearLayout root, String title, int max, int progress, Choice choice) {
        TextView label = widgets.label(title, 16);
        root.addView(label);

        SeekBar bar = new SeekBar(widgets.activity());
        bar.setMax(max);
        bar.setProgress(progress);

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar view, int value, boolean user) {
                if (user) choice.changed(value);
            }

            public void onStartTrackingTouch(SeekBar view) {}
            public void onStopTrackingTouch(SeekBar view) {}
        });

        root.addView(bar);
    }





    private void toggle(LinearLayout root, String title, boolean current, Toggle toggle) {
        Switch button = new Switch(widgets.activity());
        button.setText(title);
        button.setChecked(current);
        button.setOnCheckedChangeListener((view, value) -> toggle.changed(value));
        root.addView(button);
    }





    private void save() {
        settings.save();
        changed.run();
    }





    public void showDiagnostics(String status) {
        if (diagnostics != null) diagnostics.setText(status);
    }
}
