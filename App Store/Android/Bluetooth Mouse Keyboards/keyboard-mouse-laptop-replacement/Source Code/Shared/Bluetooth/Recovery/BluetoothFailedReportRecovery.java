package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;

final class BluetoothFailedReportRecovery {
    static void recoverFailedTransport(BluetoothMouseAndKeyboardController owner,long attempt, BluetoothDevice receiver) {
        if (owner.generation!=attempt || receiver==null || !receiver.equals(owner.host) || !owner.registered || owner.hid==null || owner.recovering) return;
        owner.recovering=true;
        owner.releaseBeforeDisconnect();
        boolean disconnected=false;
        try { disconnected=owner.hid.disconnect(receiver); } catch(RuntimeException ignored) {}
        if (!disconnected) {
            owner.stop();
            owner.listener.changed("Bluetooth transport failed. Reconnecting to the saved computer.");
            return;
        }
        owner.listener.changed("Bluetooth reports repeatedly rejected; reconnecting...");
        owner.handler.postDelayed(() -> {
            if(owner.generation==attempt && owner.recovering && receiver.equals(owner.host)) {
                owner.stop();
                owner.listener.changed("Bluetooth transport recovery timed out. Reconnecting.");
            }
        },3000);
    }
}
