package com.chad.laptopreplacement.motion;

public final class RotationVectorToAngularVelocity {
    private double w, x, y, z;
    private long previousTime;


    public void reset() {
        previousTime = 0;
    }


    public double[] update(double nw, double nx, double ny, double nz, long time) {
        double length = Math.sqrt(nw*nw + nx*nx + ny*ny + nz*nz);
        if (!Double.isFinite(length) || length < 0.01) {
            reset();
            return new double[3];
        }
        nw /= length;
        nx /= length;
        ny /= length;
        nz /= length;

        double dt = (time - previousTime) / 1_000_000_000.0;
        double dw = w*nw + x*nx + y*ny + z*nz;
        double dx = w*nx - x*nw - y*nz + z*ny;
        double dy = w*ny + x*nz - y*nw - z*nx;
        double dz = w*nz - x*ny + y*nx - z*nw;

        boolean first = previousTime == 0;
        previousTime = time;
        w = nw;
        x = nx;
        y = ny;
        z = nz;
        if (first || dt <= 0 || dt > 0.5) return new double[3];

        if (dw < 0) {
            dw = -dw;
            dx = -dx;
            dy = -dy;
            dz = -dz;
        }

        double magnitude = Math.sqrt(dx*dx + dy*dy + dz*dz);
        if (magnitude < 1e-9) return new double[3];
        double scale = 2 * Math.atan2(magnitude, dw) / (magnitude * dt);
        return new double[]{dx*scale, dy*scale, dz*scale};
    }
}
