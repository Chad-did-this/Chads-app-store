package com.chad.laptopreplacement.transmission;

final class MouseReportLatencyStatistics {
    private final ReportLatencyMeasurement oldestQueueAge = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement newestQueueAge = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement workerLockWait = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement targetSubmission = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement scheduleLateness = new ReportLatencyMeasurement();

    private int peakPendingReports;





    void record(long selectedAt,long lockRequested,long started,long finished,
                long lateness,long oldest,long newest) {
        oldestQueueAge.record(selectedAt-oldest);
        newestQueueAge.record(selectedAt-newest);
        workerLockWait.record(started-lockRequested);
        targetSubmission.record(finished-started);
        scheduleLateness.record(lateness);
    }





    void observeQueueDepth(int depth) {
        peakPendingReports = Math.max(peakPendingReports,depth);
    }





    void reset() {
        oldestQueueAge.reset();
        newestQueueAge.reset();
        workerLockWait.reset();
        targetSubmission.reset();
        scheduleLateness.reset();
        peakPendingReports = 0;
    }





    String summary() {
        return oldestQueueAge.summary("Oldest enqueue age at selection") + "\n"
                + newestQueueAge.summary("Newest enqueue age at selection") + "\n"
                + workerLockWait.summary("Mouse worker transport-lock wait") + "\n"
                + targetSubmission.summary("Mouse target call (includes shared Bluetooth lock)") + "\n"
                + scheduleLateness.summary("Worker deadline lateness") + "\n"
                + "Peak pending mouse reports: " + peakPendingReports;
    }
}
