package com.chad.laptopreplacement.reports;

public final class MouseHidReportEncoder {
    public static byte[] encodePan(int ticks) { return new byte[]{(byte)clamp(ticks)}; }



    public static int clamp(int value) {
        return Math.max(-127, Math.min(127, value));
    }

    public static byte[] encode(int buttons, int x, int y, int wheel, boolean boot) {
        if (boot) return new byte[]{(byte)(buttons & 7), (byte)clamp(x), (byte)clamp(y)};
        return new byte[]{(byte)(buttons & 7), (byte)clamp(x), (byte)clamp(y), (byte)clamp(wheel)};
    }
}
