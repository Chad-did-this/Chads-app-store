package com.chad.laptopreplacement.screen;

import android.bluetooth.BluetoothAdapter;
import android.content.Intent;

final class BluetoothDiscoverabilityRequest {
    static void discover(BluetoothApplicationSessionController owner) {
        if (!owner.mouse.ready()) return;
        owner.handler.removeCallbacks(owner.pairingTimeout);
        owner.mouse.allowPairing(true);
        Intent intent=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
        try { owner.activity.startActivityForResult(intent,12); }
        catch(RuntimeException e) { owner.mouse.allowPairing(false); owner.showStatus("Could not open Bluetooth discoverability."); }
    }
}
