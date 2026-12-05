package com.chad.gyromouse.transmission;

import java.util.Locale;

public final class InputStatistics {
    private String source="";
    private long count, intervals, intervalTotal, processingTotal, lastTimestamp, longGaps, maxGap;

    public synchronized void reset() {
        source="";
        count=intervals=intervalTotal=processingTotal=lastTimestamp=longGaps=maxGap=0;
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



    public synchronized String summary() {
        double hz=intervalTotal==0?0:1e9*intervals/intervalTotal;
        double ms=count==0?0:processingTotal/(count*1e6);
        return String.format(Locale.US,"%s input: %d samples | %.1f Hz active | %.3f ms mean processing | gaps >100 ms: %d (includes pauses) | longest %.2f ms",
                source.isEmpty()?"No":source,count,hz,ms,longGaps,maxGap/1e6);
    }
}
