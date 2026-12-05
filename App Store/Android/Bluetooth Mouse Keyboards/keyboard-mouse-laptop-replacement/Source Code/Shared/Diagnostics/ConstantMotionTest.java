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
    private int rate, count;
    private Runnable finished;

    ConstantMotionTest(BluetoothMouse mouse) { this.mouse=mouse; }



    void start(int rate, Runnable completed) {
        stop();
        if (!mouse.connected()) return;
        mouse.discardMotion();
        mouse.resetPerformance();
        this.rate=rate;
        count=0;
        finished=completed;
        started=next=SystemClock.uptimeMillis();
        main.post(tick);
    }



    private void step() {
        if(!mouse.connected() || SystemClock.uptimeMillis()-started>=8000) {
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
        long elapsed=SystemClock.uptimeMillis()-started;
        long slot=Math.max(count,(elapsed*rate)/1000+1);
        next=Math.max(started+(slot*1000+rate-1)/rate,SystemClock.uptimeMillis()+1);
        main.postAtTime(tick,next);
    }



    void stop() {
        main.removeCallbacks(tick);
        if (finished != null) mouse.discardMotion();
        finished=null;
    }
}
