package com.chad.laptopreplacement.transmission;

public final class MouseReportTransmissionClockCheck {
    private static void check(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        MouseReportTransmissionClock clock=new MouseReportTransmissionClock();
        clock.setRate(140);
        long period=MouseReportTransmissionClock.intervalFor(140);
        long start=100_000_000L;
        clock.reset(start);
        clock.afterAttempt(start,start+3_000_000L,0);
        check(clock.delay(start+3_000_000L)==period-3_000_000L,"Submission time must not be added to interval");
        check(clock.delay(start+period)==0,"Deadline");
        clock.afterAttempt(start,start+period*3,0);
        check(clock.delay(start+period*3)==0,"Overrun should not add artificial wait");
        long next=start+period*3;
        clock.afterAttempt(next,next+2_000_000L,0);
        check(clock.delay(next+2_000_000L)==period-2_000_000L,"No catch-up burst");
        clock.afterAttempt(next,next+2_000_000L,1);
        check(clock.delay(next+2_000_000L)==period*2,"Backoff on rejected submission");
        checkButtonRetryWindow();
        System.out.println("PASS: start-based deadlines, overruns, no catch-up bursts, rejection backoff and bounded button retries");
    }





    private static void checkButtonRetryWindow() {
        MouseReportTransmissionClock clock = new MouseReportTransmissionClock();
        clock.setRate(60);
        long period = MouseReportTransmissionClock.intervalFor(60);
        long start = 1_000_000_000L;
        PendingMouseReport release = new PendingMouseReport(null,0,0,0,0,true);

        for (int retry = 0; retry < 4; retry++) {
            long attemptedAt = start + retry * period;
            clock.afterAttempt(attemptedAt, attemptedAt, 0);
            check(clock.delay(attemptedAt) == period, "Button retry must use normal cadence");
            boolean allowed = MouseButtonReportRetryPolicy.canRetry(
                    release, attemptedAt, attemptedAt, clock.delay(attemptedAt));
            check(allowed, "60 Hz button retry stopped before the five-attempt limit");
        }

        long fifthAttempt = start + 4 * period;
        clock.afterAttempt(fifthAttempt,fifthAttempt,0);
        check(!MouseButtonReportRetryPolicy.canRetry(
                release,fifthAttempt,fifthAttempt,clock.delay(fifthAttempt)),
                "Retry outside the 80 ms window");

        clock.setRate(30);
        period = MouseReportTransmissionClock.intervalFor(30);
        PendingMouseReport slowRelease = new PendingMouseReport(null,0,0,0,0,true);

        for (int retry = 0; retry < 3; retry++) {
            long attemptedAt = start + retry * period;
            clock.afterAttempt(attemptedAt,attemptedAt,0);
            boolean allowed = MouseButtonReportRetryPolicy.canRetry(
                    slowRelease,attemptedAt,attemptedAt,clock.delay(attemptedAt));
            check(allowed == (retry < 2), "30 Hz retry window must end before stale motion");
        }

        PendingMouseReport blockedRelease = new PendingMouseReport(null,0,0,0,0,true);
        long finished = start + 100_000_000L;
        clock.afterAttempt(start,finished,0);
        check(!MouseButtonReportRetryPolicy.canRetry(
                blockedRelease,start,finished,clock.delay(finished)),
                "A blocking submission must not extend the retry window");
    }
}
