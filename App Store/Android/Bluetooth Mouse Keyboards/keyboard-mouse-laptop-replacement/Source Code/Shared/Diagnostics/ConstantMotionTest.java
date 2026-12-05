package com.chad.gyromouse.screen;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.chad.gyromouse.connection.BluetoothMouse;

final class ConstantMotionTest {
    private final BluetoothMouse mouse;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::step;
    private long started, next;
    private int period, count, limit;
    private Runnable finished;

    ConstantMotionTest(BluetoothMouse mouse) { this.mouse=mouse; }



    void start(int rate, Runnable completed) {
        stop();
        if (!mouse.connected()) return;
        mouse.discardMotion();
        mouse.resetPerformance();
        period=Math.max(1,Math.round(1000f/rate));
        limit=rate*8;
        count=0;
        finished=completed;
        started=next=SystemClock.uptimeMillis();
        main.post(tick);
    }



    private void step() {
        if(!mouse.connected() || count>=limit || SystemClock.uptimeMillis()-started>=8500) {
            Runnable callback=finished;
            stop();
            if(callback!=null) callback.run();
            return;
        }
        // Bounded back-and-forth travel to avoid driving the cursor off screen.
        int dx=(count/20)%2==0?2:-2;
        long now=System.nanoTime();
        mouse.move(dx,0);
        mouse.noteInput("Synthetic test",now,System.nanoTime()-now);
        count++;
        next=Math.max(next+period,SystemClock.uptimeMillis()+1);
        main.postAtTime(tick,next);
    }



    void stop() {
        main.removeCallbacks(tick);
        finished=null;
    }
}
