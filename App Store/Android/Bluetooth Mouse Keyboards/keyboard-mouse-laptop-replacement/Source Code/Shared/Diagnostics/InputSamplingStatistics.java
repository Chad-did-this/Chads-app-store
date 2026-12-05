package com.chad.laptopreplacement.transmission;

import java.util.Locale;

public final class InputSamplingStatistics {
    private String source="";
    private long count, intervals, intervalTotal, processingTotal, lastTimestamp, longGaps, maxGap;
    private long touchSamples, touchDispatches, touchAgeTotal, touchAgeMax;

    public synchronized void reset() {
        source="";
        count=intervals=intervalTotal=processingTotal=lastTimestamp=longGaps=maxGap=0;
        touchSamples=touchDispatches=touchAgeTotal=touchAgeMax=0;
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



    public synchronized void recordTouch(long timestamp,long processing,int samples,long ageMs) {
        record("Trackpad",timestamp,processing);
        touchSamples+=Math.max(1,samples);
        touchDispatches++;
        touchAgeTotal+=ageMs;
        touchAgeMax=Math.max(touchAgeMax,ageMs);
    }



    public synchronized String summary() {
        double hz=intervalTotal==0?0:1e9*intervals/intervalTotal;
        double ms=count==0?0:processingTotal/(count*1e6);
        String result=String.format(Locale.US,"%s input: %d samples | %.1f Hz active | %.3f ms mean processing | gaps >100 ms: %d (includes pauses) | longest %.2f ms",
                source.isEmpty()?"No":source,count,hz,ms,longGaps,maxGap/1e6);
        if(touchDispatches>0) result+=String.format(Locale.US,"\nTouch samples: %d in %d callbacks | delivery age mean %.2f ms, max %d ms",touchSamples,touchDispatches,(double)touchAgeTotal/touchDispatches,touchAgeMax);
        return result;
    }
}
