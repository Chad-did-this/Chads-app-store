package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;

final class BluetoothHidReportTransport {
    private final Object transportLock = new Object();
    private final BluetoothReportTimingStatistics timing = new BluetoothReportTimingStatistics();





    boolean send(BluetoothHidDevice device, BluetoothDevice receiver, int reportId, byte[] bytes) {
        long timingGeneration = timing.generation();
        long requested = System.nanoTime();
        long acquired;
        long finished;
        boolean accepted;

        synchronized (transportLock) {
            acquired = System.nanoTime();
            try {
                accepted = device.sendReport(receiver,reportId,bytes);
            } catch (RuntimeException failure) {
                accepted = false;
            }
            finished = System.nanoTime();
        }

        timing.record(timingGeneration,reportId,requested,acquired,finished);
        return accepted;
    }





    void resetTiming() {
        timing.reset();
    }





    String timingSummary() {
        return timing.summary();
    }
}
