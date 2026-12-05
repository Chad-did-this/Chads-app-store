package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;

final class BluetoothPairedDeviceConnection {
    static void connect(BluetoothMouseAndKeyboardController owner,BluetoothDevice device) {
        if (!owner.registered || owner.hid == null) { owner.listener.changed("Start mouse mode first."); return; }
        if (owner.host != null) { owner.listener.changed("Disconnect the current device first."); return; }
        if (owner.connecting) return;
        owner.selected = device;
        owner.discoverable = false;
        try { owner.connecting = owner.hid.connect(device); }
        catch (RuntimeException failure) { owner.connecting=false; }
        if (owner.connecting) owner.listener.changed("Connecting... Accept any prompt on the receiving device.");
        else owner.listener.changed("Connection could not start. Pair from the receiving device first.");
        if (owner.connecting) {
            long attempt = ++owner.connectionAttempt;
            owner.handler.postDelayed(() -> {
                if (owner.connectionAttempt == attempt && owner.connecting && owner.host == null) {
                    owner.connecting = false;
                    try { if(owner.hid!=null) owner.hid.disconnect(device); } catch(RuntimeException ignored) {}
                    owner.listener.changed("Connection timed out. Choose a paired device to retry.");
                }
            }, 15000);
        }
    }





    static void disconnect(BluetoothMouseAndKeyboardController owner) {
        owner.discoverable = false;
        owner.selected = null;
        if (owner.host != null && owner.hid != null) {
            owner.releaseBeforeDisconnect();
            owner.hid.disconnect(owner.host);
        } else owner.listener.changed("No connected device.");
    }
}
