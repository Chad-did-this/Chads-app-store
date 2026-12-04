package com.chad.gamepad.connection.pairing;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class PairingGuard {
    private final SharedPreferences preferences;
    private final Set<String> previous=new HashSet<>();
    private String mode;
    private boolean initialized;

    public PairingGuard(Context context) {
        preferences=context.getSharedPreferences("hid_pairing_v5",Context.MODE_PRIVATE);
    }

    private String modeName(boolean keyboardOnly) {
        return keyboardOnly?"keyboard":"combo";
    }

    public boolean savedKeyboardMode() {
        return "keyboard".equals(preferences.getString("last_mode","combo"));
    }

    public void changeMode(boolean keyboardOnly) {
        String next=modeName(keyboardOnly);
        if(!next.equals(mode)) {
            // A host's descriptor cache is tied to its Bluetooth pairing, not the app name.
            preferences.edit().remove("approved_keyboard").remove("approved_combo").putString("last_mode",next).apply();
            mode=next;
            initialized=false;
        }
    }

    public void begin(Set<BluetoothDevice> bonded,boolean keyboardOnly) {
        mode=modeName(keyboardOnly);
        String last=preferences.getString("last_mode","");
        if(!mode.equals(last)) {
            preferences.edit().remove("approved_keyboard").remove("approved_combo").putString("last_mode",mode).apply();
        }
        previous.clear();
        for(BluetoothDevice device:bonded) previous.add(device.getAddress());
        initialized=true;
    }

    public boolean permitted(BluetoothDevice device) {
        if(!initialized || device==null) return false;
        String address=device.getAddress();
        return address.equals(preferences.getString("approved_"+mode,"")) || !previous.contains(address);
    }

    public void accept(BluetoothDevice device) {
        if(permitted(device)) preferences.edit().putString("approved_"+mode,device.getAddress()).apply();
    }
}
