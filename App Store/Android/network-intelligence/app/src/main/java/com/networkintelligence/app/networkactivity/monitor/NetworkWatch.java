package com.networkintelligence.app.networkactivity.monitor;

import android.os.Handler;
import android.os.Looper;

public final class NetworkWatch {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable task;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            task.run();
            handler.postDelayed(this, 1500);
        }
    };

    public NetworkWatch(Runnable task) { this.task = task; }

    public void start() { handler.removeCallbacks(tick); handler.post(tick); }
    public void stop() { handler.removeCallbacks(tick); }
}
