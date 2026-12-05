package com.chad.gyromouse.transmission;

import java.util.Locale;

final class TransmissionStatistics {
    private long attempts, accepted, rejected, activeIntervals, intervalTotal, durationTotal;
    private long latenessTotal, queueAgeTotal, lastMovement, movementReports, regularIntervals;

    synchronized void reset() {
        attempts=accepted=rejected=activeIntervals=intervalTotal=durationTotal=0;
        latenessTotal=queueAgeTotal=lastMovement=movementReports=regularIntervals=0;
    }



    synchronized void record(long started,long finished,long lateness,long queued,boolean success,boolean movement) {
        attempts++;
        if(success) accepted++; else rejected++;
        durationTotal+=Math.max(0,finished-started);
        latenessTotal+=lateness;
        queueAgeTotal+=Math.max(0,started-queued);
        if(success && movement) {
            movementReports++;
            long gap=started-lastMovement;
            if(lastMovement!=0 && gap>0 && gap<=100_000_000L) {
                activeIntervals++;
                intervalTotal+=gap;
                if(gap>=5_000_000L && gap<=9_000_000L) regularIntervals++;
            }
            lastMovement=started;
        }
    }



    synchronized String summary() {
        double hz=intervalTotal==0?0:1e9*activeIntervals/intervalTotal;
        double regular=activeIntervals==0?0:100.0*regularIntervals/activeIntervals;
        return String.format(Locale.US,
            "Output: %d accepted / %d rejected | %d movement reports\nActive movement submissions: %.1f Hz | %.1f%% of gaps 5–9 ms\nMean submit %.2f ms | latest input queue age %.2f ms | schedule lateness %.2f ms",
            accepted,rejected,movementReports,hz,regular,ms(durationTotal,attempts),ms(queueAgeTotal,attempts),ms(latenessTotal,attempts));
    }

    private static double ms(long sum,long count) { return count==0?0:sum/(count*1e6); }
}
