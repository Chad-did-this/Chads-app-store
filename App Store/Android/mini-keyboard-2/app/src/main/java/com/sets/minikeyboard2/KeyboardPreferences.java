package com.sets.minikeyboard2;

import android.content.Context;
import android.content.SharedPreferences;

final class KeyboardPreferences {

    static final String ENABLED = "cube_enabled";
    static final String WISPR_MODE = "wispr_mode";
    private static final String SKIN_MANUAL = "wispr_skin_manual";
    private static final String SKIN_RIGHT = "wispr_skin_right";
    private static final String SKIN_HEIGHT = "wispr_skin_height";
    private static final String SKIN_INSET = "wispr_skin_inset";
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

    boolean isManualSkin() {
        return preferences.getBoolean(SKIN_MANUAL, false);
    }

    void setManualSkin(boolean manual) {
        preferences.edit().putBoolean(SKIN_MANUAL, manual).apply();
    }

    boolean isSkinOnRight() {
        return preferences.getBoolean(SKIN_RIGHT, true);
    }

    void setSkinOnRight(boolean right) {
        preferences.edit().putBoolean(SKIN_RIGHT, right).apply();
    }

    int getSkinHeight() {
        return clamp(preferences.getInt(SKIN_HEIGHT, 60), 0, 100);
    }

    void setSkinHeight(int height) {
        preferences.edit().putInt(SKIN_HEIGHT, clamp(height, 0, 100)).apply();
    }

    int getSkinInset() {
        return clamp(preferences.getInt(SKIN_INSET, 86), 60, 180);
    }

    void setSkinInset(int inset) {
        preferences.edit().putInt(SKIN_INSET, clamp(inset, 60, 180)).apply();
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
