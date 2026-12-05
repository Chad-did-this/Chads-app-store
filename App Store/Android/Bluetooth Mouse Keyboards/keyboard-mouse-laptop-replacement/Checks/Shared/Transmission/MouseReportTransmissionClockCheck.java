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
        checkMovementBacklogBudget();
        checkTimestampedMovement();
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




    private static void checkMovementBacklogBudget() {
        MouseReportTransmissionClock clock = new MouseReportTransmissionClock();
        clock.setRate(60);
        check(clock.pendingMovementBudget() == 4,"60 Hz movement budget");
        clock.setRate(240);
        check(clock.pendingMovementBudget() == 19,"240 Hz movement budget");
        clock.setRate(30);
        check(clock.pendingMovementBudget() == 2,"30 Hz movement budget");
    }





    private static void checkTimestampedMovement() {
        long now = 1_000_000_000L;
        MouseReportTransmissionController.Target target = (buttons,x,y,wheel) -> true;
        PendingMouseReport old = new PendingMouseReport(target,0,30,0,0,false,false,now);
        PendingMouseReport fresh = new PendingMouseReport(target,0,10,0,0,false,false,now+100_000_000L);

        check(PendingMouseMovementAccumulator.canMerge(old,target,0,false,now+7_000_000L),
                "Nearby samples should merge");
        check(!PendingMouseMovementAccumulator.canMerge(old,target,0,false,now+9_000_000L),
                "Do not merge fresh movement into an old time slice");
        check(old.expired(now+121_000_000L) && !fresh.expired(now+121_000_000L),
                "Fresh movement must expire independently from old movement");

        MouseReportTransmissionController output = new MouseReportTransmissionController();
        try {
            synchronized (output.queueLock) {
                output.clock.setRate(60);
                output.queue.add(old);
                output.queue.add(fresh);
                PendingMouseReportBacklogLimit.trim(output,now+121_000_000L);
                check(output.queue.size()==1 && output.queue.peek()==fresh,
                        "Expiration discarded fresh movement");
                check(output.statistics().contains("X 30 | Y 0"),"Expired displacement not counted");

                output.queue.clear();
                output.stats.reset();
                PendingMouseReport press = new PendingMouseReport(target,1,0,0,0,true,false,now);
                PendingMouseReport release = new PendingMouseReport(target,0,0,0,0,true,false,now);
                output.queue.add(press);
                for (int i=0;i<6;i++) {
                    output.queue.add(new PendingMouseReport(target,1,i+1,0,0,false,false,now+i));
                }
                output.queue.add(release);

                PendingMouseReportBacklogLimit.trim(output,now+6);
                check(output.queue.size()==6,"Movement budget must preserve four newest chunks and two button edges");
                check(output.queue.peekFirst()==press && output.queue.peekLast()==release,"Pressure reordered clicks");
                check(output.statistics().contains("X 3 | Y 0"),"Oldest displaced movement not counted");
            }
        } finally {
            output.close();
        }
    }
}
