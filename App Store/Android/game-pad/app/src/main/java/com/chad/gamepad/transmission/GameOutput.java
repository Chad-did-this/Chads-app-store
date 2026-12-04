package com.chad.gamepad.transmission;

import com.chad.gamepad.reports.GameReports;
import java.util.*;
import java.util.concurrent.*;

public final class GameOutput {
    public interface Target { boolean send(int id,byte[] report); }
    private static final class Edge {
        final int id; final byte[] report;
        Edge(int id,byte[] report) {this.id=id;this.report=report;}
    }

    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Edge> edges=new ArrayDeque<>();
    private Target target;
    private byte[] keyboard=new byte[8];
    private int buttons,dx,dy,wheel,failures;
    private long motionTime,next;
    private int rate=120;
    private boolean scheduled,closed;

    public synchronized void setRate(int value) {
        if(value<60||value>240) throw new IllegalArgumentException("rate");
        rate=value;
    }

    public synchronized void setTarget(Target value) {
        target=value; edges.clear(); keyboard=new byte[8]; buttons=dx=dy=wheel=failures=0; next=0;
        if(value!=null) {edges.add(new Edge(1,new byte[8]));edges.add(new Edge(2,new byte[4]));schedule();}
    }

    public synchronized void state(Set<Integer> keys,int mask) {
        if(target==null||closed) return;
        byte[] nextKeys=GameReports.keyboard(keys);
        if(!Arrays.equals(keyboard,nextKeys)) {keyboard=nextKeys;edges.add(new Edge(1,nextKeys));}
        mask &= 7;
        if(buttons!=mask) {buttons=mask;edges.add(new Edge(2,GameReports.mouse(mask,0,0,0)));}
        if(edges.size()>64) {
            // Drop obsolete transitions under overload, but preserve the final held state.
            edges.clear();edges.add(new Edge(1,keyboard));edges.add(new Edge(2,GameReports.mouse(buttons,0,0,0)));
        }
        schedule();
    }

    public synchronized void move(int x,int y,int scroll) {
        if(target==null||closed) return;
        long now=System.nanoTime();
        if(now-motionTime>120000000L) dx=dy=wheel=0;
        dx=bound(dx,x);dy=bound(dy,y);wheel=bound(wheel,scroll);motionTime=now;
        schedule();
    }

    private static int bound(int previous,int delta) {
        return (int)Math.max(-254,Math.min(254,(long)previous+delta));
    }

    private void schedule() {
        if(scheduled||closed||target==null||(edges.isEmpty()&&dx==0&&dy==0&&wheel==0)) return;
        scheduled=true;
        worker.schedule(this::sendOne,Math.max(0,next-System.nanoTime()),TimeUnit.NANOSECONDS);
    }

    private synchronized void sendOne() {
        scheduled=false;
        if(closed||target==null) return;
        if(System.nanoTime()<next) {schedule();return;}
        if(System.nanoTime()-motionTime>120000000L) dx=dy=wheel=0;
        Edge edge=edges.peekFirst();
        int x=GameReports.clamp(dx),y=GameReports.clamp(dy),w=GameReports.clamp(wheel);
        if(edge==null&&x==0&&y==0&&w==0) return;
        boolean success=false;
        try {success=target.send(edge==null?2:edge.id,edge==null?GameReports.mouse(buttons,x,y,w):edge.report);}
        catch(RuntimeException ignored) {}
        if(success) {
            failures=0;
            if(edge!=null) edges.removeFirst(); else {dx-=x;dy-=y;wheel-=w;}
        } else {
            failures=Math.min(5,failures+1);
            if(edge==null) dx=dy=wheel=0;
        }
        next=System.nanoTime()+Math.min(200000000L,(1000000000L/rate)*(1L<<failures));
        schedule();
    }

    public synchronized byte[] current(int id) {
        return id==1?keyboard.clone():GameReports.mouse(buttons,0,0,0);
    }

    public synchronized void release() {
        dx=dy=wheel=0;
        edges.clear();keyboard=new byte[8];buttons=0;
        if(target!=null) {edges.add(new Edge(1,new byte[8]));edges.add(new Edge(2,new byte[4]));schedule();}
    }

    public synchronized void releaseAndClear() {
        if(target!=null) {
            try {target.send(1,new byte[8]);target.send(2,new byte[4]);} catch(RuntimeException ignored) {}
        }
        setTarget(null);
    }

    public synchronized void close() {releaseAndClear();closed=true;worker.shutdownNow();}
}
