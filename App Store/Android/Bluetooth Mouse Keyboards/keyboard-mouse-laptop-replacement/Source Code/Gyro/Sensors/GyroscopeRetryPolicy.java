package com.chad.laptopreplacement.motion;

public final class GyroscopeRetryPolicy {
    private static final long TIMEOUT_MILLISECONDS = 2500;





    public static boolean readingsStalled(long now,long lastReading) {
        return now-lastReading >= TIMEOUT_MILLISECONDS;
    }





    public static boolean retryDue(long now,long lastRegistrationAttempt) {
        return now-lastRegistrationAttempt >= TIMEOUT_MILLISECONDS;
    }
}
