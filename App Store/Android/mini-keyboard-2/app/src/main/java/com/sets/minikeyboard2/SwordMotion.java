package com.sets.minikeyboard2;

final class SwordMotion {

    static final long SWING_MS = 240;
    static final float PIVOT_X = .505f;
    static final float PIVOT_Y = .475f;

    static final class Pose {
        final float angle;
        final float dx;
        final float dy;

        Pose(float angle, float dx, float dy) {
            this.angle = angle;
            this.dx = dx;
            this.dy = dy;
        }
    }

    static Pose pose(long elapsedMs, float swingProgress) {
        double time = elapsedMs / 1000.0;
        float progress = clamp(swingProgress, 0f, 1f);
        float closedSwing = (float) Math.sin(Math.PI * progress);
        float swing = closedSwing * (float) Math.sin(Math.PI * (2f * progress - .30f));
        float angle = .075f * (float) Math.sin(time * 1.65) + .24f * swing;
        float x = .009f * (float) Math.sin(time * 1.25) + .022f * swing;
        float y = .014f * (float) Math.sin(time * 1.95) - .014f * closedSwing;
        return new Pose(angle, x, y);
    }

    static float phase(long elapsedMs) {
        return clamp(elapsedMs / (float) SWING_MS, 0f, 1f);
    }

    static int loopFrame(long elapsedMs, int frames, long durationMs) {
        return (int) (Math.floorMod(elapsedMs, durationMs) * frames / durationMs);
    }

    static int actionFrame(float progress, int frames) {
        return Math.min(frames - 1, (int) (clamp(progress, 0f, 1f) * frames));
    }

    static float swordWeight(float x, float y) {
        return smooth(.30f, .37f, x) * (1f - smooth(.65f, .72f, x))
                * smooth(.10f, .18f, y) * (1f - smooth(.77f, .84f, y));
    }

    private static float smooth(float left, float right, float value) {
        float t = clamp((value - left) / (right - left), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }
}
