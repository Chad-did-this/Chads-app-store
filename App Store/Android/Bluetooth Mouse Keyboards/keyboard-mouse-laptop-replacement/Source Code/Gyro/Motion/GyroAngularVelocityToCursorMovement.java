package com.chad.laptopreplacement.motion;

public final class GyroAngularVelocityToCursorMovement {
    private long previousTime;
    private double remainderX, remainderY;

    public void reset() {
        previousTime = 0;
        remainderX = remainderY = 0;
    }


    public int[] update(double x, double y, double z, long time, double sensitivity,
                        double deadZone, boolean topEdge, boolean invertX, boolean invertY) {
        long elapsed = time - previousTime;
        boolean first = previousTime == 0;
        previousTime = time;

        if (first || elapsed <= 0 || elapsed > 500_000_000L ||
                !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            remainderX = remainderY = 0;
            return new int[]{0, 0};
        }

        double seconds = Math.min(elapsed / 1_000_000_000.0, 0.1);
        double horizontal = topEdge ? -z : -y;
        double vertical = -x;
        if (Math.abs(horizontal) < deadZone) horizontal = 0;
        if (Math.abs(vertical) < deadZone) vertical = 0;

        double dx = remainderX + horizontal * seconds * sensitivity * (invertX ? -1 : 1);
        double dy = remainderY + vertical * seconds * sensitivity * (invertY ? -1 : 1);
        int ix = (int)dx;
        int iy = (int)dy;
        remainderX = dx - ix;
        remainderY = dy - iy;
        return new int[]{ix, iy};
    }
}
