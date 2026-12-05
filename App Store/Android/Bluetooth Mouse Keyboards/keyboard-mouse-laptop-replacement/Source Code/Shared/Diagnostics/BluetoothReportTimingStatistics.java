package com.chad.laptopreplacement.connection;

import com.chad.laptopreplacement.transmission.ReportLatencyMeasurement;

final class BluetoothReportTimingStatistics {
    private final ReportLatencyMeasurement mouseLockWait = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement mouseApiCall = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement keyboardLockWait = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement keyboardApiCall = new ReportLatencyMeasurement();

    private volatile long generation;





    long generation() {
        return generation;
    }





    synchronized void record(long selectedGeneration,int reportId,long requested,long acquired,long finished) {
        if (selectedGeneration != generation) return;

        if (reportId == 2) {
            keyboardLockWait.record(acquired-requested);
            keyboardApiCall.record(finished-acquired);
        } else {
            mouseLockWait.record(acquired-requested);
            mouseApiCall.record(finished-acquired);
        }
    }





    synchronized void reset() {
        generation++;
        mouseLockWait.reset();
        mouseApiCall.reset();
        keyboardLockWait.reset();
        keyboardApiCall.reset();
    }





    synchronized String summary() {
        return mouseLockWait.summary("Mouse shared Bluetooth lock wait") + "\n"
                + mouseApiCall.summary("Mouse Android sendReport call") + "\n"
                + keyboardLockWait.summary("Keyboard shared Bluetooth lock wait") + "\n"
                + keyboardApiCall.summary("Keyboard Android sendReport call");
    }
}
