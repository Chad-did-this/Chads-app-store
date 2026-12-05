package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import java.util.List;
import java.util.function.Consumer;

final class PairedDevicePicker {
    static void show(Activity activity, BluetoothMouseAndKeyboardController mouse, Consumer<String> status) {
        if (!mouse.ready()) return;
        List<BluetoothDevice> devices=mouse.paired();
        if (devices.isEmpty()) { status.accept("No paired devices. Use Make discoverable first."); return; }
        String[] names=new String[devices.size()];
        for (int i = 0;i < devices.size();i++) {
            BluetoothDevice d=devices.get(i);
            names[i]=(d.getName() == null?"Bluetooth device":d.getName())+" ("+d.getAddress()+")";
        }
        new AlertDialog.Builder(activity).setTitle("Connect to a paired device")
            .setItems(names,(dialog,i)->mouse.connect(devices.get(i)))
            .setNegativeButton("Cancel",null).show();
    }
}
