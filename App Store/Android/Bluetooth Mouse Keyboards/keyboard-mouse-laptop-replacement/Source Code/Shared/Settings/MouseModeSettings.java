package com.chad.laptopreplacement.screen;

import android.content.SharedPreferences;

public final class MouseModeSettings {
    private final SharedPreferences preferences;

    public double sensitivity;
    public double deadZone;
    public boolean topEdge;
    public boolean invertX;
    public boolean invertY;
    public int sensorType;
    public int reportRate;
    public int trackpadRate;
    public float trackpadSensitivity;





    public MouseModeSettings(SharedPreferences preferences) {
        this.preferences = preferences;
        sensitivity = preferences.getInt("sensitivity", 900);
        deadZone = preferences.getInt("dead_zone_v2", 3) / 1000.0;
        topEdge = preferences.getBoolean("top_v2", true);
        invertX = preferences.getBoolean("invert_x", false);
        invertY = preferences.getBoolean("invert_y", false);
        sensorType = preferences.getInt("sensor_type", -1);
        reportRate = preferences.getInt("rate", 140);
        if (reportRate != 60 && reportRate != 90 && (reportRate < 120 || reportRate > 240 || reportRate % 20 != 0)) reportRate = 140;
        trackpadRate = preferences.getInt("trackpad_rate",60);
        if (trackpadRate != 30 && trackpadRate != 60 && trackpadRate != 90 && (trackpadRate < 120 || trackpadRate > 240 || trackpadRate % 20 != 0)) trackpadRate=60;
        trackpadSensitivity = Math.max(0.3f, Math.min(5f, preferences.getFloat("trackpad_sensitivity",1.5f)));
    }





    public void save() {
        preferences.edit()
                .putInt("sensitivity", (int) sensitivity)
                .putInt("dead_zone_v2", (int) Math.round(deadZone * 1000))
                .putBoolean("top_v2", topEdge)
                .putBoolean("invert_x", invertX)
                .putBoolean("invert_y", invertY)

                .putInt("sensor_type", sensorType)
                .putInt("rate", reportRate)
                .putInt("trackpad_rate",trackpadRate)
                .putFloat("trackpad_sensitivity",trackpadSensitivity)
                .apply();
    }
}
