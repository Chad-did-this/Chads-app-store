package com.chad.laptopreplacement.transmission;

import java.util.Locale;

public final class InputSamplingStatistics {
    private String source="";
    private long count, intervals, intervalTotal, processingTotal, lastTimestamp, longGaps, maxGap;
    private long touchSamples, touchDispatches;
    private final ReportLatencyMeasurement oldestTouchDelivery = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement newestTouchDelivery = new ReportLatencyMeasurement();
    private final ReportLatencyMeasurement touchProcessing = new ReportLatencyMeasurement();

    public synchronized void reset() {
        source="";
        count=intervals=intervalTotal=processingTotal=lastTimestamp=longGaps=maxGap=0;
        touchSamples=touchDispatches=0;
        oldestTouchDelivery.reset();
        newestTouchDelivery.reset();
        touchProcessing.reset();
    }



    public synchronized void record(String name,long sampleTimestamp,long processingNanos) {
        if(!source.equals(name)) { reset(); source=name; }
        count++;
        processingTotal+=Math.max(0,processingNanos);
        long gap=sampleTimestamp-lastTimestamp;
        if(lastTimestamp!=0 && gap>0) {
            maxGap=Math.max(maxGap,gap);
            if(gap>100_000_000L) longGaps++;
        }
        if(lastTimestamp!=0 && gap>0 && gap<=100_000_000L) {
            intervals++;
            intervalTotal+=gap;
        }
        lastTimestamp=sampleTimestamp;
    }



    public synchronized void recordTouch(long timestamp,long processing,int samples,long oldestAgeMs,long newestAgeMs) {
        record("Trackpad",timestamp,processing);
        touchSamples+=Math.max(1,samples);
        touchDispatches++;
        oldestTouchDelivery.record(oldestAgeMs*1_000_000L);
        newestTouchDelivery.record(newestAgeMs*1_000_000L);
        touchProcessing.record(processing);
    }



    public synchronized String summary() {
        double hz=intervalTotal==0?0:1e9*intervals/intervalTotal;
        double ms=count==0?0:processingTotal/(count*1e6);
        String result=String.format(Locale.US,"%s input: %d samples | %.1f Hz active | %.3f ms mean processing | gaps >100 ms: %d (includes pauses) | longest %.2f ms",
                source.isEmpty()?"No":source,count,hz,ms,longGaps,maxGap/1e6);
        if (touchDispatches>0) {
            result += String.format(Locale.US,"\nTouch MOVE samples: %d in %d callbacks",touchSamples,touchDispatches)
                    + "\n" + oldestTouchDelivery.summary("Oldest touch sample delivery age")
                    + "\n" + newestTouchDelivery.summary("Newest touch sample delivery age")
                    + "\n" + touchProcessing.summary("Touch MOVE processing");
        }
        return result;
    }
}
