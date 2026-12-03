package com.chad.securitycamera.health;

public final class ThermalPolicy {
    public enum Decision { RECORD, PAUSE, STOP }

    public static final int PAUSE_TENTHS_C = 400;
    public static final int RESUME_TENTHS_C = 360;
    public static final int SEVERE = 3;
    public static final int MODERATE = 2;

    private ThermalPolicy() {}

    public static Decision decide(int temperature, int thermalStatus,
                                  boolean batteryHealthy, boolean previouslyPaused) {
        if (!batteryHealthy || temperature < 0 || temperature > 700 ||
                thermalStatus < 0 || thermalStatus >= SEVERE) {
            return Decision.STOP;
        }

        if (temperature >= PAUSE_TENTHS_C || thermalStatus >= MODERATE) {
            return Decision.PAUSE;
        }

        if (previouslyPaused &&
                (temperature > RESUME_TENTHS_C || thermalStatus != 0)) {
            return Decision.PAUSE;
        }

        return Decision.RECORD;
    }
}
