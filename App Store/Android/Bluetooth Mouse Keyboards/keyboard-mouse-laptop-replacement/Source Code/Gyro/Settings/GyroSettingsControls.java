package com.chad.gyromouse.screen;

import android.hardware.Sensor;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

final class GyroSettingsControls {
    private final ScreenWidgets widgets;
    private final SettingWidgets controls;
    private final AimSettings settings;
    private final Runnable changed;

    GyroSettingsControls(ScreenWidgets widgets, SettingWidgets controls, AimSettings settings, Runnable changed) {
        this.widgets=widgets;
        this.controls=controls;
        this.settings=settings;
        this.changed=changed;
    }



    void addSensitivity(LinearLayout root) {
        controls.slider(root, "Sensitivity", 2800, (int) settings.sensitivity - 200, value -> {
            settings.sensitivity = value + 200;
            changed.run();
        });

        controls.slider(root, "Steady-hand dead zone", 60, (int) (settings.deadZone * 1000), value -> {
            settings.deadZone = value / 1000.0;
            changed.run();
        });
    }




    void addDirection(LinearLayout root) {
        controls.toggle(root, "Aim with top edge", settings.topEdge, value -> {
            settings.topEdge = value;
            changed.run();
        });

        controls.toggle(root, "Invert horizontal", settings.invertX, value -> {
            settings.invertX = value;
            changed.run();
        });

        controls.toggle(root, "Invert vertical", settings.invertY, value -> {
            settings.invertY = value;
            changed.run();
        });
    }




    void addSensor(LinearLayout root) {
        root.addView(widgets.label("Motion sensor", 18));

        int[] types = {-1, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
                Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR,
                Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER};

        String[] labels = {"Automatic", "Gyroscope", "Raw gyroscope", "Game rotation",
                "Rotation vector", "Gravity (tilt only)", "Accelerometer (tilt only)"};

        controls.choose(root, labels, types, settings.sensorType, value -> {
            if (settings.sensorType == value) return;
            settings.sensorType = value;
            changed.run();
        });
    }
}
