package com.sets.minikeyboard2;

import android.content.Context;
import android.content.SharedPreferences;

final class KeyboardPreferences {

    static final String ENABLED = "cube_enabled";
    static final String WISPR_MODE = "wispr_mode";
    static final String PERSISTENT = "stay_visible";
    static final String SIZE = "cube_size";
    static final String OPACITY = "cube_opacity";
    static final String ANIMATED = "cube_animated";
    static final String X = "cube_x";
    static final String Y = "cube_y";
    static final String POSITION_RESET = "position_revision";
    static final String REFRESH = "refresh_revision";

    private final SharedPreferences preferences;

    KeyboardPreferences(Context context) {
        preferences = context.getSharedPreferences("keyboard_preferences", Context.MODE_PRIVATE);
        migrate();
    }

    private synchronized void migrate() {
        if (preferences.getInt("schema_version", 0) >= 3) {
            return;
        }

        SharedPreferences.Editor editor = preferences.edit()
                .putInt("schema_version", 3)
                .putBoolean(ENABLED, true)
                .putInt(SIZE, preferences.getInt("sword_size", 84))
                .putInt(OPACITY, preferences.getInt("sword_opacity", 100))
                .putBoolean(ANIMATED, preferences.getBoolean("sword_animated", true));

        if (preferences.contains("sword_x")) {
            editor.putInt(X, preferences.getInt("sword_x", 0));
        }

        if (preferences.contains("sword_y")) {
            editor.putInt(Y, preferences.getInt("sword_y", 0));
        }

        editor.remove("sword_enabled").remove("sword_size").remove("sword_opacity")
                .remove("sword_animated").remove("sword_x").remove("sword_y")
                .remove("position_reset").apply();
    }

    boolean isEnabled() {
        return preferences.getBoolean(ENABLED, true);
    }

    void setEnabled(boolean enabled) {
        preferences.edit().putBoolean(ENABLED, enabled).apply();
    }

    boolean isWisprMode() {
        return preferences.getBoolean(WISPR_MODE, false);
    }

    void setWisprMode(boolean enabled) {
        preferences.edit().putBoolean(WISPR_MODE, enabled).apply();
    }

    boolean staysVisible() {
        return preferences.getBoolean(PERSISTENT, true);
    }

    void setStaysVisible(boolean visible) {
        preferences.edit().putBoolean(PERSISTENT, visible).apply();
    }

    int getSize() {
        return clamp(preferences.getInt(SIZE, 84), 40, 120);
    }

    void setSize(int size) {
        preferences.edit().putInt(SIZE, clamp(size, 40, 120)).apply();
    }

    int getOpacity() {
        return clamp(preferences.getInt(OPACITY, 100), 20, 100);
    }

    void setOpacity(int opacity) {
        preferences.edit().putInt(OPACITY, clamp(opacity, 20, 100)).apply();
    }

    boolean isAnimated() {
        return preferences.getBoolean(ANIMATED, true);
    }

    void setAnimated(boolean animated) {
        preferences.edit().putBoolean(ANIMATED, animated).apply();
    }

    int getX(int fallback) {
        return preferences.getInt(X, fallback);
    }

    int getY(int fallback) {
        return preferences.getInt(Y, fallback);
    }

    void savePosition(int x, int y) {
        preferences.edit().putInt(X, x).putInt(Y, y).apply();
    }

    void resetPosition() {
        preferences.edit().remove(X).remove(Y)
                .putLong(POSITION_RESET, System.nanoTime()).apply();
    }

    void requestRefresh() {
        preferences.edit().putLong(REFRESH, System.nanoTime()).apply();
    }

    void addListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.registerOnSharedPreferenceChangeListener(listener);
    }

    void removeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener);
    }

    private int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
