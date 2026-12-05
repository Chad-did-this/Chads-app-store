package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;

public final class SavedPairedComputer {
    private final SharedPreferences preferences;





    public SavedPairedComputer(Context context) {
        preferences = context.getSharedPreferences("last_computer", Context.MODE_PRIVATE);
    }





    public void remember(String address) {
        if (address == null || address.isEmpty()) return;
        preferences.edit().putString("address", address).apply();
    }





    public boolean hasSaved() {
        return preferences.contains("address");
    }




    public BluetoothDevice find(List<BluetoothDevice> paired) {
        String address = preferences.getString("address", null);
        if (address == null) return null;

        for (BluetoothDevice device : paired) {
            if (address.equals(device.getAddress())) return device;
        }

        return null;
    }
}
