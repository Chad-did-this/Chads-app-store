package com.chad.securitycamera.camera;

public final class ResolutionOptions {
    private static final int[] HEIGHTS = {100, 144, 240, 320};
    public static final int DEFAULT_HEIGHT = 320;

    private ResolutionOptions() {}

    public static String[] labels() {
        String[] result = new String[HEIGHTS.length];
        for (int i = 0; i < HEIGHTS.length; i++) {
            result[i] = HEIGHTS[i] + "p target";
        }
        return result;
    }

    public static int heightAt(int index) {
        return index >= 0 && index < HEIGHTS.length ? HEIGHTS[index] : DEFAULT_HEIGHT;
    }

    public static int indexOf(int height) {
        for (int i = 0; i < HEIGHTS.length; i++) {
            if (HEIGHTS[i] == height) return i;
        }
        return HEIGHTS.length - 1;
    }

    public static int normalize(int height) {
        return heightAt(indexOf(height));
    }

    // Prefer native modes at or below the target. If none exist, choose the smallest above it.
    public static int preference(int nativeHeight, int requestedHeight) {
        int target = normalize(requestedHeight);
        return nativeHeight <= target ? target - nativeHeight : 1000 + nativeHeight - target;
    }
}
