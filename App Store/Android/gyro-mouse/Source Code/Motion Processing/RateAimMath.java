package com.chad.gyromouse.motion;

public final class RateAimMath {
    private static final double NEUTRAL_ANGLE = Math.toRadians(5);
    private static final double FULL_SPEED_ANGLE = Math.toRadians(35);

    private long previousTime;
    private double horizontalAngle;
    private double verticalAngle;
    private double remainderX;
    private double remainderY;





    public void reset() {
        previousTime = 0;
        horizontalAngle = 0;
        verticalAngle = 0;
        remainderX = 0;
        remainderY = 0;
    }





    public int[] update(double x, double y, double z, long time, double sensitivity,
                        double deadZone, boolean topEdge, boolean invertX, boolean invertY) {
        long elapsed = time - previousTime;
        boolean first = previousTime == 0;
        previousTime = time;

        if (first || elapsed <= 0 || elapsed > 500_000_000L
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            horizontalAngle = verticalAngle = remainderX = remainderY = 0;
            return new int[]{0, 0};
        }

        double seconds = Math.min(elapsed / 1_000_000_000.0, 0.1);
        double horizontalRate = topEdge ? -z : -y;
        double verticalRate = -x;

        if (Math.abs(horizontalRate) >= deadZone) {
            horizontalAngle = wrap(horizontalAngle + horizontalRate * seconds);
        }

        if (Math.abs(verticalRate) >= deadZone) {
            verticalAngle = wrap(verticalAngle + verticalRate * seconds);
        }

        double dx = remainderX + speed(horizontalAngle) * seconds * sensitivity * (invertX ? -1 : 1);
        double dy = remainderY + speed(verticalAngle) * seconds * sensitivity * (invertY ? -1 : 1);

        int wholeX = (int) dx;
        int wholeY = (int) dy;
        remainderX = dx - wholeX;
        remainderY = dy - wholeY;

        if (Math.abs(horizontalAngle) <= NEUTRAL_ANGLE) remainderX = 0;
        if (Math.abs(verticalAngle) <= NEUTRAL_ANGLE) remainderY = 0;

        return new int[]{wholeX, wholeY};
    }





    private static double speed(double angle) {
        double magnitude = Math.abs(angle);
        if (magnitude <= NEUTRAL_ANGLE) return 0;

        double fraction = (magnitude - NEUTRAL_ANGLE) / (FULL_SPEED_ANGLE - NEUTRAL_ANGLE);
        return Math.copySign(Math.min(1, fraction), angle);
    }





    private static double wrap(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }
}
