package com.chad.laptopreplacement.transmission;

import java.util.Locale;

public final class ReportLatencyMeasurement {
    private long count;
    private long total;
    private long maximum;





    public void record(long nanoseconds) {
        long duration = Math.max(0L,nanoseconds);
        count++;
        total += duration;
        maximum = Math.max(maximum,duration);
    }





    public void reset() {
        count = total = maximum = 0;
    }





    public String summary(String label) {
        if (count == 0) return label + ": no samples";

        return String.format(Locale.US,"%s: mean %.3f ms | max %.3f ms | n=%d",
                label,total/(count*1e6),maximum/1e6,count);
    }
}
