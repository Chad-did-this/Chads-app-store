package com.chad.laptopreplacement.transmission;

public final class MouseReportLatencyStatisticsCheck {
    private static final long MS = 1_000_000L;





    public static void main(String[] args) {
        checkOldestAndNewestQueueAges();
        checkTouchDeliveryAges();
        checkResetAndEmptyMeasurement();
        System.out.println("PASS: distinct oldest/newest queue and touch ages, independent timings, peak depth and reset");
    }





    private static void require(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }





    private static void checkOldestAndNewestQueueAges() {
        MouseReportTransmissionStatistics stats = new MouseReportTransmissionStatistics();

        stats.observeQueueDepth(4);
        stats.observeQueueDepth(2);
        stats.record(100*MS,101*MS,103*MS,109*MS,3*MS,60*MS,90*MS,true,true);
        stats.record(200*MS,201*MS,201*MS,205*MS,1*MS,180*MS,195*MS,false,true);

        String summary = stats.summary();
        require(summary.contains("Oldest enqueue age at selection: mean 30.000 ms | max 40.000 ms | n=2"),summary);
        require(summary.contains("Newest enqueue age at selection: mean 7.500 ms | max 10.000 ms | n=2"),summary);
        require(summary.contains("Mouse worker transport-lock wait: mean 1.000 ms | max 2.000 ms | n=2"),summary);
        require(summary.contains("Mouse target call (includes shared Bluetooth lock): mean 5.000 ms | max 6.000 ms | n=2"),summary);
        require(summary.contains("Worker deadline lateness: mean 2.000 ms | max 3.000 ms | n=2"),summary);
        require(summary.contains("Peak pending mouse reports: 4"),summary);
        require(summary.contains("1 accepted / 1 rejected"),summary);

        stats.reset();
        require(stats.summary().contains("Oldest enqueue age at selection: no samples"),"Old queue age survived reset");
        require(stats.summary().contains("Peak pending mouse reports: 0"),"Peak survived reset");
    }





    private static void checkTouchDeliveryAges() {
        InputSamplingStatistics stats = new InputSamplingStatistics();
        stats.recordTouch(100*MS,3*MS,4,30,5);
        stats.recordTouch(110*MS,1*MS,2,10,3);
        String summary = stats.summary();

        require(summary.contains("Touch MOVE samples: 6 in 2 callbacks"),summary);
        require(summary.contains("Oldest touch sample delivery age: mean 20.000 ms | max 30.000 ms | n=2"),summary);
        require(summary.contains("Newest touch sample delivery age: mean 4.000 ms | max 5.000 ms | n=2"),summary);
        require(summary.contains("Touch MOVE processing: mean 2.000 ms | max 3.000 ms | n=2"),summary);

        stats.reset();
        require(!stats.summary().contains("Touch MOVE samples"),"Touch counts survived reset");
    }





    private static void checkResetAndEmptyMeasurement() {
        ReportLatencyMeasurement measurement = new ReportLatencyMeasurement();
        require(measurement.summary("test").equals("test: no samples"),"Empty result represented as zero");
        measurement.record(0);
        require(measurement.summary("test").contains("mean 0.000 ms | max 0.000 ms | n=1"),"Zero sample lost");
        measurement.reset();
        require(measurement.summary("test").equals("test: no samples"),"Reset did not clear measurement");
    }
}
