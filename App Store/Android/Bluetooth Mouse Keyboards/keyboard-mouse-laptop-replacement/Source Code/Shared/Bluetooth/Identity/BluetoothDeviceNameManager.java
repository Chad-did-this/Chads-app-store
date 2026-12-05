package com.chad.laptopreplacement.device;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.SharedPreferences;

public final class BluetoothDeviceNameManager {
    public static final String MOUSE_NAME = "Laptop Replacement";
    private static final String ORIGINAL = "original_name";

    private final BluetoothAdapter adapter;
    private final SharedPreferences saved;





    public BluetoothDeviceNameManager(Context context, BluetoothAdapter adapter) {
        this.adapter = adapter;
        saved = context.getSharedPreferences("bluetooth_name", Context.MODE_PRIVATE);
    }





    public boolean apply() {
        if (adapter == null) return false;
        try {
            if (!adapter.isEnabled()) return false;
            String current = adapter.getName();

            if (MOUSE_NAME.equals(current)) return true;
            if (current == null || current.isEmpty()) return false;

            if (!saved.edit().putString(ORIGINAL, current).commit()) return false;

            if (adapter.setName(MOUSE_NAME)) return true;

            saved.edit().remove(ORIGINAL).apply();
        } catch (RuntimeException ignored) {}

        return false;
    }





    public void restore() {
        if (adapter == null) return;
        String original = saved.getString(ORIGINAL, null);
        if (original == null) return;

        try {
            if (!adapter.isEnabled()) return;

            String current = adapter.getName();
            if (current == null) return;

            if (!MOUSE_NAME.equals(current) || adapter.setName(original)) {
                saved.edit().remove(ORIGINAL).apply();
            }
        } catch (RuntimeException ignored) {}
    }
}
