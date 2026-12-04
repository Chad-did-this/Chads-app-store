package com.chad.gyromouse.motion;

public final class AimMath {
    private double previousYaw, previousPitch, remainderX, remainderY;
    private long previousTime;
    private boolean primed;

    public void reset() {
        primed = false;
        previousTime = 0;
        remainderX = remainderY = 0;
    }


    public int[] update(double east, double north, double up, long time, double sensitivity,
                        double deadZone, boolean invertX, boolean invertY) {
        double horizontal = Math.hypot(east, north);
        if (!Double.isFinite(horizontal) || !Double.isFinite(up) || horizontal < 0.17) {
            reset();
            return new int[]{0, 0};
        }

        double yaw = Math.atan2(east, north);
        double pitch = Math.atan2(up, horizontal);
        long elapsed = time - previousTime;
        double dx = Math.atan2(Math.sin(yaw - previousYaw), Math.cos(yaw - previousYaw));
        double dy = pitch - previousPitch;
        previousYaw = yaw;
        previousPitch = pitch;
        previousTime = time;

        if (!primed || elapsed <= 0 || elapsed > 100_000_000L) {
            primed = true;
            remainderX = remainderY = 0;
            return new int[]{0, 0};
        }

        double threshold = deadZone * elapsed / 1_000_000_000.0;
        if (Math.abs(dx) < threshold) dx = 0;
        if (Math.abs(dy) < threshold) dy = 0;
        double x = remainderX + dx * sensitivity * (invertX ? -1 : 1);
        double y = remainderY - dy * sensitivity * (invertY ? -1 : 1);
        int ix = (int)x;
        int iy = (int)y;
        remainderX = x - ix;
        remainderY = y - iy;
        return new int[]{ix, iy};
    }
}
