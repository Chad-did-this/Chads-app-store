package com.chad.laptopreplacement.connection;



final class BluetoothInputPerformanceReporting {
    static void noteInput(BluetoothMouseAndKeyboardController owner,String source,long timestamp,long processing) {
        owner.inputStats.record(source,timestamp,processing);
    }

    static void resetPerformance(BluetoothMouseAndKeyboardController owner) {
        owner.inputStats.reset();
        owner.output.resetStatistics();
    }

    static String performanceStatus(BluetoothMouseAndKeyboardController owner) {
        return "Keyboard failed batches: " + owner.keyboard.failedBatches() + "\n" + (owner.lowLatencyRequested ? "Low-latency QoS requested (not verified)" : "Default Bluetooth QoS") + "\n" + owner.inputStats.summary() + "\n" + owner.output.statistics();
    }

    static String reportStatus(BluetoothMouseAndKeyboardController owner) {
        return owner.acceptedReports.get() + " movement reports accepted | " + owner.failedReports.get() + " rejected";
    }
}
