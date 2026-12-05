package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;

final class BluetoothHidReportTransport {
    synchronized boolean send(BluetoothHidDevice device, BluetoothDevice receiver, int reportId, byte[] bytes) {
        try {
            return device.sendReport(receiver, reportId, bytes);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
