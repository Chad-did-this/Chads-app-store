package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import java.util.concurrent.locks.ReentrantLock;

final class BluetoothHidReportTransport {
    private final ReentrantLock transportLock = new ReentrantLock(true);
    private final BluetoothReportTimingStatistics timing = new BluetoothReportTimingStatistics();





    boolean send(BluetoothHidDevice device, BluetoothDevice receiver, int reportId, byte[] bytes) {
        long timingGeneration = timing.generation();
        long requested = System.nanoTime();
        long acquired;
        long finished;
        boolean accepted;

        transportLock.lock();
        try {
            acquired = System.nanoTime();
            try {
                accepted = device.sendReport(receiver,reportId,bytes);
            } catch (RuntimeException failure) {
                accepted = false;
            }
            finished = System.nanoTime();
        } finally {
            transportLock.unlock();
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
