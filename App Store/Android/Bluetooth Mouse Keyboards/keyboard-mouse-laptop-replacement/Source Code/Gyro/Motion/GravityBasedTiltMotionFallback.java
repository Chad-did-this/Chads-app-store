package com.chad.laptopreplacement.motion;

public final class GravityBasedTiltMotionFallback {
    private double gx, gy, gz;
    private long previousTime;

    public void reset() {
        previousTime = 0;
    }


    public double[] update(double x, double y, double z, long time) {
        double length = Math.sqrt(x*x + y*y + z*z);
        if (!Double.isFinite(length) || length < 1) {
            reset();
            return new double[]{0, 0, 0};
        }

        x /= length;
        y /= length;
        z /= length;
        double dt = (time - previousTime) / 1_000_000_000.0;
        if (previousTime == 0 || dt <= 0 || dt > 0.15) {
            gx = x;
            gy = y;
            gz = z;
            previousTime = time;
            return new double[]{0, 0, 0};
        }

        previousTime = time;
        double weight = 1 - Math.exp(-dt / 0.07);
        x = gx + (x - gx) * weight;
        y = gy + (y - gy) * weight;
        z = gz + (z - gz) * weight;
        length = Math.sqrt(x*x + y*y + z*z);
        if (length < 0.1) {
            reset();
            return new double[]{0, 0, 0};
        }

        x /= length;
        y /= length;
        z /= length;
        double[] rate = {(y*gz-z*gy)/dt, (z*gx-x*gz)/dt, (x*gy-y*gx)/dt};
        gx = x;
        gy = y;
        gz = z;
        return rate;
    }
}
