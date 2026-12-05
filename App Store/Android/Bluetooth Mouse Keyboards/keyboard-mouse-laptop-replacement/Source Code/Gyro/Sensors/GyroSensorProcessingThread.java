package com.chad.laptopreplacement.motion;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;

final class GyroSensorProcessingThread {
    private final HandlerThread thread = new HandlerThread("Mouse motion sensor", Process.THREAD_PRIORITY_DISPLAY);
    private final Handler handler;

    GyroSensorProcessingThread() {
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    Handler handler() { return handler; }

    void close() { thread.quitSafely(); }
}
