package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothHidDeviceAppQosSettings;

final class BluetoothMouseQualityOfServiceSettings {
    static BluetoothHidDeviceAppQosSettings outgoing() {
        return new BluetoothHidDeviceAppQosSettings(
                BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                0, 0, 0, 7000, 2000);
    }
}
