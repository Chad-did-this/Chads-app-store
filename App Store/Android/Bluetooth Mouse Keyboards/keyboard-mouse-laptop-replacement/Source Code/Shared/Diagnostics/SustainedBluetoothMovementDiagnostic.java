package com.chad.laptopreplacement.screen;

import android.os.Handler;
import android.os.Looper;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Consumer;

final class SustainedBluetoothMovementDiagnostic {
    private static final long WINDOW=10_000_000_000L;
    private final BluetoothMouseAndKeyboardController mouse;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pending;
    private long generation, started, period;
    private int count, window;
    private final StringBuilder results=new StringBuilder();
    private Consumer<String> finished;

    SustainedBluetoothMovementDiagnostic(BluetoothMouseAndKeyboardController mouse) { this.mouse=mouse; }



    synchronized void start(int rate,Consumer<String> completed) {
        stop();
        if(!mouse.connected()) return;
        mouse.discardMotion();
        mouse.resetPerformance();
        period=(1_000_000_000L+rate-1)/rate;
        count=window=0;
        results.setLength(0);
        results.append("30-second fixed motion test at ").append(rate).append(" Hz");
        finished=completed;
        started=System.nanoTime();
        long run=generation;
        pending=worker.schedule(()->step(run),0,TimeUnit.NANOSECONDS);
    }



    private synchronized void step(long run) {
        if(run!=generation || finished==null) return;
        long now=System.nanoTime();
        long elapsed=now-started;
        if(elapsed>=(window+1)*WINDOW) {
            results.append("\n\n").append(window*10).append("–").append((window+1)*10)
                .append(" seconds:\n").append(mouse.performanceStatus());
            window++;
            if(window<3) mouse.resetPerformance();
        }
        if(!mouse.connected() || window>=3) {
            if(window<3) results.append("\n\nDisconnected before completion.\n").append(mouse.performanceStatus());
            Consumer<String> callback=finished;
            String result=results.toString();
            finished=null;
            pending=null;
            mouse.discardMotion();
            main.post(()->{ synchronized(this) { if(run!=generation) return; } callback.accept(result); });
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
