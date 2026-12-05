package com.chad.laptopreplacement.connection;

import android.os.SystemClock;

final class BluetoothKeyboardZoomShortcutRateLimiter {
    private static final long MINIMUM_INTERVAL_MILLISECONDS = 70;
    private static final int CONTROL_MODIFIER = 1;
    private static final int EQUALS_KEY = 46;
    private static final int MINUS_KEY = 45;
    private long lastZoomMilliseconds;



    void send(KeyboardReportTransmissionQueue keyboard,boolean zoomIn) {
        long now=SystemClock.uptimeMillis();
        if(now-lastZoomMilliseconds<MINIMUM_INTERVAL_MILLISECONDS) return;
        lastZoomMilliseconds=now;
        keyboard.shortcut(CONTROL_MODIFIER,zoomIn?EQUALS_KEY:MINUS_KEY);
    }
}
