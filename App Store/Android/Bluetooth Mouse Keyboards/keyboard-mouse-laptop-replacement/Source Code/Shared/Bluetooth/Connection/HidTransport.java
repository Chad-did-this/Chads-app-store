package com.chad.gyromouse.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;

final class HidTransport {
    synchronized boolean send(BluetoothHidDevice device, BluetoothDevice receiver, int reportId, byte[] bytes) {
        try {
            return device.sendReport(receiver, reportId, bytes);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
