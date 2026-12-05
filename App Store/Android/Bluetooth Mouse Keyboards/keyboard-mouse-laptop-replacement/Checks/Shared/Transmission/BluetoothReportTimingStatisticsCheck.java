package com.chad.laptopreplacement.connection;

public final class BluetoothReportTimingStatisticsCheck {
    private static final long MS = 1_000_000L;





    public static void main(String[] args) {
        BluetoothReportTimingStatistics timing = new BluetoothReportTimingStatistics();
        long generation = timing.generation();

        timing.record(generation,1,10*MS,13*MS,18*MS);
        timing.record(generation,3,20*MS,21*MS,23*MS);
        timing.record(generation,2,30*MS,36*MS,40*MS);

        String summary = timing.summary();
        require(summary.contains("Mouse shared Bluetooth lock wait: mean 2.000 ms | max 3.000 ms | n=2"),summary);
        require(summary.contains("Mouse Android sendReport call: mean 3.500 ms | max 5.000 ms | n=2"),summary);
        require(summary.contains("Keyboard shared Bluetooth lock wait: mean 6.000 ms | max 6.000 ms | n=1"),summary);
        require(summary.contains("Keyboard Android sendReport call: mean 4.000 ms | max 4.000 ms | n=1"),summary);

        timing.reset();
        timing.record(generation,1,40*MS,50*MS,60*MS);
        require(timing.summary().contains("Mouse Android sendReport call: no samples"),"Old in-flight measurement survived reset");

        timing.record(timing.generation(),0,70*MS,70*MS,72*MS);
        require(timing.summary().contains("Mouse Android sendReport call: mean 2.000 ms | max 2.000 ms | n=1"),"Boot report missing");
        require(timing.summary().contains("Keyboard Android sendReport call: no samples"),"Keyboard counters survived reset");

        System.out.println("PASS: separate Bluetooth lock and API times, mouse/keyboard isolation and reset generations");
    }





    private static void require(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }
}
