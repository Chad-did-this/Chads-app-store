package com.chad.laptopreplacement.transmission;

import java.util.Locale;

final class MouseReportTransmissionStatistics {
    private long accepted, rejected, activeIntervals, intervalTotal;
    private long lastMovement, movementReports, regularIntervals;
    private final MouseReportLatencyStatistics latency = new MouseReportLatencyStatistics();
    private long longGaps, maxGap, resets, dropped, expectedPeriod=MouseReportTransmissionClock.intervalFor(140);
    private long discardedHorizontalMovement, discardedVerticalMovement;
    private long discardedVerticalScroll, discardedHorizontalScroll;

    synchronized void rate(int hz) { expectedPeriod=MouseReportTransmissionClock.intervalFor(hz); }

    synchronized void reset() {
        accepted=rejected=activeIntervals=intervalTotal=0;
        lastMovement=movementReports=regularIntervals=0;
        longGaps=maxGap=resets=dropped=0;
        latency.reset();
        discardedHorizontalMovement=discardedVerticalMovement=0;
        discardedVerticalScroll=discardedHorizontalScroll=0;
    }



    synchronized void dropped(long count) { dropped+=count; }

    synchronized void recovery() { resets++; }





    synchronized void discardedDisplacement(int horizontal,int vertical,int scroll,boolean pan) {
        discardedHorizontalMovement += Math.abs((long)horizontal);
        discardedVerticalMovement += Math.abs((long)vertical);

        if (pan) discardedHorizontalScroll += Math.abs((long)scroll);
        else discardedVerticalScroll += Math.abs((long)scroll);
    }



    synchronized void observeQueueDepth(int depth) {
        latency.observeQueueDepth(depth);
    }





    synchronized void record(long selectedAt,long lockRequested,long started,long finished,
                             long lateness,long oldest,long newest,boolean success,boolean movement) {
        if(success) accepted++; else rejected++;
        latency.record(selectedAt,lockRequested,started,finished,lateness,oldest,newest);
        if(success && movement) {
            movementReports++;
            long gap=started-lastMovement;
            if(lastMovement!=0 && gap>0) {
                maxGap=Math.max(maxGap,gap);
                if(gap>100_000_000L) longGaps++;
                else {
                    activeIntervals++;
                    intervalTotal+=gap;
                    if(Math.abs(gap-expectedPeriod)<=expectedPeriod*0.25) regularIntervals++;
                }
            }
            lastMovement=started;
        }
    }



    synchronized String summary() {
        double hz=intervalTotal==0?0:1e9*activeIntervals/intervalTotal;
        double regular=activeIntervals==0?0:100.0*regularIntervals/activeIntervals;
        return String.format(Locale.US,
            "Output: %d accepted / %d rejected | %d movement reports\nActive movement: %.1f Hz | %.1f%% within 25%% of target interval (%.2f ms)\nGaps >100 ms: %d (includes pauses) | longest %.2f ms\nDiscarded queued reports: %d | recovery events: %d\nDiscarded displacement (absolute counts): X %d | Y %d | vertical scroll %d | horizontal scroll %d\n%s",
            accepted,rejected,movementReports,hz,regular,expectedPeriod/1e6,longGaps,maxGap/1e6,dropped,resets,
            discardedHorizontalMovement,discardedVerticalMovement,discardedVerticalScroll,discardedHorizontalScroll,
            latency.summary());
    }

}
