package com.chad.laptopreplacement.transmission;

import java.util.concurrent.TimeUnit;

final class MouseReportTransmissionClock {
    private static final long MAX_BACKOFF = TimeUnit.MILLISECONDS.toNanos(200);
    private static final long MAX_PENDING_MOVEMENT_DURATION = TimeUnit.MILLISECONDS.toNanos(80);
    private long period = intervalFor(140);
    private long deadline = System.nanoTime();

    static long intervalFor(int rate) {
        return (1_000_000_000L + rate - 1) / rate;
    }



    void setRate(int rate) {
        if (rate != 20 && rate != 30 && rate != 60 && rate != 90
                && (rate < 120 || rate > 240 || rate % 20 != 0)) {
            throw new IllegalArgumentException("Unsupported report rate");
        }
        period = intervalFor(rate);
    }



    int pendingMovementBudget() {
        return (int)Math.max(1L,Math.min(64L,MAX_PENDING_MOVEMENT_DURATION/period));
    }





    void reset(long now) { deadline = now; }

    long delay(long now) { return Math.max(0L, deadline - now); }

    long lateness(long now) { return Math.max(0L, now - deadline); }



    void afterAttempt(long started, long finished, int failures) {
        if (failures == 0) {
            // A start-to-start deadline, not a delay after completion.
            // If a send overruns its deadline, send at most one report when available.
            deadline = started + period;
        } else {
            deadline = finished + Math.min(MAX_BACKOFF, period * (1L << Math.min(5, failures)));
        }
    }
}
