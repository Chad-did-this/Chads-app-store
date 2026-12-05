package com.chad.laptopreplacement.transmission;

import java.util.concurrent.TimeUnit;

final class MouseButtonReportRetryPolicy {
    static final long MAXIMUM_RETRY_WINDOW = TimeUnit.MILLISECONDS.toNanos(80);





    static boolean canRetry(PendingMouseReport report, long attemptStarted,
                            long attemptFinished, long nextAttemptDelay) {
        if (report.firstRejectedButtonAttempt == Long.MIN_VALUE) {
            report.firstRejectedButtonAttempt = attemptStarted;
        }

        long elapsed = Math.max(0L, attemptFinished - report.firstRejectedButtonAttempt);
        return elapsed < MAXIMUM_RETRY_WINDOW
                && nextAttemptDelay <= MAXIMUM_RETRY_WINDOW - elapsed;
    }
}
