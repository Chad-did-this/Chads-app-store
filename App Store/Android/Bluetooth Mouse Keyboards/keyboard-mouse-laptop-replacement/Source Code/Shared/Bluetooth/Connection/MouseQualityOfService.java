package com.chad.gyromouse.connection;

import android.bluetooth.BluetoothHidDeviceAppQosSettings;

final class MouseQualityOfService {
    static BluetoothHidDeviceAppQosSettings outgoing() {
        return new BluetoothHidDeviceAppQosSettings(
                BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                0, 0, 0, 7000, 2000);
    }
}
