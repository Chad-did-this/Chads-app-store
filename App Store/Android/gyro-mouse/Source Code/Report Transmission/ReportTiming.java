package com.chad.gyromouse.transmission;

import java.util.concurrent.TimeUnit;

final class ReportTiming {
    private static final long MAX_BACKOFF = TimeUnit.MILLISECONDS.toNanos(200);

    static long intervalFor(int rate) {
        return (1_000_000_000L + rate - 1) / rate;
    }

    static long nextSend(long started, long finished, long interval, int failures) {
        long delay = Math.min(MAX_BACKOFF, interval * (1L << failures));
        return Math.max(started + delay, finished + interval / 4);
    }

    private ReportTiming() {}
}
