package com.chad.gyromouse.motion;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;

final class SensorWorker {
    private final HandlerThread thread = new HandlerThread("Mouse motion sensor", Process.THREAD_PRIORITY_DISPLAY);
    private final Handler handler;

    SensorWorker() {
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    Handler handler() { return handler; }

    void close() { thread.quitSafely(); }
}
