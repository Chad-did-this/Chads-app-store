package com.sets.minikeyboard2;

final class CubeGesture {

    enum Result {
        IGNORE, DRAG, TAP, DROP, DISMISS
    }

    private final float touchSlop;
    private final long tapTimeout;
    private float startX;
    private float startY;
    private long startTime;
    private boolean active;
    private boolean dragging;

    CubeGesture(float touchSlop, long tapTimeout) {
        this.touchSlop = touchSlop;
        this.tapTimeout = tapTimeout;
    }

    boolean start(float x, float y, long time, boolean hitArtwork) {
        active = hitArtwork;
        dragging = false;
        startX = x;
        startY = y;
        startTime = time;
        return active;
    }

    Result move(float x, float y) {
        if (!active) {
            return Result.IGNORE;
        }

        if (distance(x, y) > touchSlop) {
            dragging = true;
        }

        return dragging ? Result.DRAG : Result.IGNORE;
    }

    Result finish(float x, float y, long time, boolean overCloseTarget) {
        if (!active) {
            cancel();
            return Result.IGNORE;
        }

        Result result = Result.IGNORE;

        if (dragging) {
            result = overCloseTarget ? Result.DISMISS : Result.DROP;
        } else if (distance(x, y) <= touchSlop && time - startTime < tapTimeout) {
            result = Result.TAP;
        }

        cancel();
        return result;
    }

    boolean isDragging() {
        return dragging;
    }

    float deltaX(float x) {
        return x - startX;
    }

    float deltaY(float y) {
        return y - startY;
    }

    void cancel() {
        active = false;
        dragging = false;
    }

    static boolean insideCircle(float x, float y, float centerX, float centerY, float radius) {
        return Math.hypot(x - centerX, y - centerY) <= radius;
    }

    private double distance(float x, float y) {
        return Math.hypot(x - startX, y - startY);
    }
}
