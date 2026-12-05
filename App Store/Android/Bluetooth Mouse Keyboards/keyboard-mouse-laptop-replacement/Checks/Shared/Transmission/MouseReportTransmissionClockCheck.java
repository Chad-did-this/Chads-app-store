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
        System.out.println("PASS: start-based deadlines, overruns, no catch-up bursts, rejection backoff");
    }
}
