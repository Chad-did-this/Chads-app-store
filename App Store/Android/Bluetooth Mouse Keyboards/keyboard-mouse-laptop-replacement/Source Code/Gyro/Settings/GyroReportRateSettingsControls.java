package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;

final class GyroReportRateSettingsControls {
    static void addReportRate(SettingsPage owner,LinearLayout root) {
        root.addView(owner.widgets.label("Gyro Bluetooth report rate", 18));
        int[] values = {60, 90, 120, 140, 160, 180, 200, 220, 240};
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) labels[i] = values[i] + " Hz";

        owner.controls.choose(root, labels, values, owner.settings.reportRate, value -> {
            if (owner.settings.reportRate == value) return;
            owner.settings.reportRate = value;
            owner.save();
        });
    }
}
