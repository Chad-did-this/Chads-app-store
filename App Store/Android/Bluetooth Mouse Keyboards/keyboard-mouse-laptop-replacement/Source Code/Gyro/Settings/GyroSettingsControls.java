package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;

final class GyroSettingsControls {
    private final ApplicationPageWidgets widgets;
    private final SettingsInputWidgets controls;
    private final MouseModeSettings settings;
    private final Runnable changed;

    GyroSettingsControls(ApplicationPageWidgets widgets, SettingsInputWidgets controls, MouseModeSettings settings, Runnable changed) {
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
        root.addView(widgets.label("Motion sensor: Gyroscope only",18));
        root.addView(widgets.label("Relative Aim uses Android TYPE_GYROSCOPE. No rotation-vector or tilt fallback.",13));
    }
}
