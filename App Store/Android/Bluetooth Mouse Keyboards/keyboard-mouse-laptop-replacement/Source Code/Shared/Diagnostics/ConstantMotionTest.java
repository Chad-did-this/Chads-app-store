package com.chad.gyromouse.screen;

import android.os.Handler;
import android.os.Looper;
import com.chad.gyromouse.connection.BluetoothMouse;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;

final class ConstantMotionTest {
    private final BluetoothMouse mouse;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pending;
    private long generation, started, period;
    private int count;
    private Runnable finished;

    ConstantMotionTest(BluetoothMouse mouse) { this.mouse=mouse; }



    synchronized void start(int rate,Runnable completed) {
        stop();
        if(!mouse.connected()) return;
        mouse.discardMotion();
        mouse.resetPerformance();
        period=(1_000_000_000L+rate-1)/rate;
        count=0;
        finished=completed;
        started=System.nanoTime();
        long run=generation;
        pending=worker.schedule(()->step(run),0,TimeUnit.NANOSECONDS);
    }



    private synchronized void step(long run) {
        if(run!=generation || finished==null) return;
        long now=System.nanoTime();
        if(!mouse.connected() || now-started>=8_000_000_000L) {
            Runnable callback=finished;
            finished=null;
            main.post(()->{ synchronized(this) { if(run!=generation) return; } callback.run(); });
            return;
        }
        mouse.move((count/20)%2==0?2:-2,0);
        mouse.noteInput("Synthetic test",now,System.nanoTime()-now);
        count++;
        long delay=Math.max(0,now+period-System.nanoTime());
        pending=worker.schedule(()->step(run),delay,TimeUnit.NANOSECONDS);
    }



    synchronized void stop() {
        generation++;
        if(pending!=null) pending.cancel(false);
        if(finished!=null || pending!=null) mouse.discardMotion();
        pending=null;
        finished=null;
    }



    synchronized void close() {
        stop();
        worker.shutdownNow();
    }
}
