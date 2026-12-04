package com.chad.gamepad.transmission;

import com.chad.gamepad.reports.GameReports;
import java.util.*;
import java.util.concurrent.*;

public final class GameOutput {
    public interface Target { boolean send(int id,byte[] report); }

    private static final int KEYBOARD=GameReports.KEYBOARD, MOUSE=GameReports.MOUSE;
    private static final long MAX_MOTION_AGE=40_000_000L;
    private static final long MAX_EDGE_AGE=65_000_000L;

    private static final class Edge {
        final int id;
        final byte[] report;
        final long time=System.nanoTime();
        Edge(int id,byte[] report) {this.id=id;this.report=report;}
    }

    private final Object lock=new Object();
    private final Object transport=new Object();
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final ArrayDeque<Edge> edges=new ArrayDeque<>();
    private volatile Target target;
    private byte[] keyboard=new byte[8];
    private int buttons,sentButtons,dx,dy,wheel,failures,rate=120;
    private long motionTime,next,generation,motionRevision;
    private boolean scheduled,closed;

    public void setRate(int value) {
        if(value<60||value>240) throw new IllegalArgumentException("rate");
        synchronized(lock) {rate=value;}
    }

    public void setTarget(Target value) {
        synchronized(lock) {
            generation++;target=value;edges.clear();keyboard=new byte[8];
            buttons=sentButtons=dx=dy=wheel=failures=0;next=0;motionRevision++;
            if(value!=null) {resync();schedule();}
        }
    }

    private void resync() {
        edges.clear();
        edges.add(new Edge(KEYBOARD,keyboard));
        edges.add(new Edge(MOUSE,GameReports.mouse(buttons,0,0,0)));
    }

    public void state(Set<Integer> keys,int mask) {
        byte[] nextKeys=GameReports.keyboard(keys);
        synchronized(lock) {
            if(target==null||closed) return;
            if(!Arrays.equals(keyboard,nextKeys)) {keyboard=nextKeys;edges.add(new Edge(KEYBOARD,nextKeys));}
            mask&=7;
            if(buttons!=mask) {buttons=mask;edges.add(new Edge(MOUSE,GameReports.mouse(mask,0,0,0)));}
            if(edges.size()>16) resync();
            schedule();
        }
    }

    public void move(int x,int y,int scroll) {
        if(x==0&&y==0&&scroll==0) return;
        synchronized(lock) {
            if(target==null||closed) return;
            long now=System.nanoTime();
            if(now-motionTime>MAX_MOTION_AGE) {dx=dy=wheel=0;motionRevision++;}
            dx=bound(dx,x);dy=bound(dy,y);wheel=bound(wheel,scroll);motionTime=now;
            schedule();
        }
    }

    private static int bound(int previous,int delta) {
        return (int)Math.max(-254,Math.min(254,(long)previous+delta));
    }

    private void schedule() {
        if(scheduled||closed||target==null||(edges.isEmpty()&&dx==0&&dy==0&&wheel==0)) return;
        scheduled=true;
        worker.schedule(this::sendOne,Math.max(0,next-System.nanoTime()),TimeUnit.NANOSECONDS);
    }

    private void sendOne() {
        final Target receiver;
        final long session, revision;
        final Edge edge;
        final int x,y,w,reportId;
        final byte[] data;
        synchronized(lock) {
            if(closed||target==null) {scheduled=false;return;}
            long now=System.nanoTime();
            if(now<next) {scheduled=false;schedule();return;}
            if(now-motionTime>MAX_MOTION_AGE) {dx=dy=wheel=0;motionRevision++;}
            if(!edges.isEmpty()&&now-edges.peekFirst().time>MAX_EDGE_AGE) resync();
            receiver=target;session=generation;revision=motionRevision;
            edge=edges.pollFirst();
            x=GameReports.clamp(dx);y=GameReports.clamp(dy);w=GameReports.clamp(wheel);
            if(edge==null&&x==0&&y==0&&w==0) {scheduled=false;return;}
            reportId=edge==null?MOUSE:edge.id;
            data=edge==null?GameReports.mouse(sentButtons,x,y,w):edge.report;
            if(edge==null) {dx-=x;dy-=y;wheel-=w;}
        }

        boolean success=false;
        synchronized(transport) {
            if(target==receiver) {
                try {success=receiver.send(reportId,data);}
                catch(RuntimeException ignored) {}
            }
        }

        synchronized(lock) {
            if(!closed&&generation==session) {
                if(success) {
                    failures=0;
                    if(edge!=null&&edge.id==MOUSE) sentButtons=edge.report[0]&7;
                } else {
                    failures=Math.min(4,failures+1);
                    if(edge!=null) {
                        if(System.nanoTime()-edge.time<MAX_EDGE_AGE&&edges.size()<16) edges.addFirst(edge);
                        else resync();
                    } else if(revision==motionRevision&&System.nanoTime()-motionTime>MAX_MOTION_AGE) {
                        dx=dy=wheel=0;motionRevision++;
                    }
                }
                next=System.nanoTime()+Math.min(80_000_000L,(1_000_000_000L/rate)*(1L<<failures));
            }
            scheduled=false;schedule();
        }
    }

    public byte[] current(int id) {
        synchronized(lock) {return id==KEYBOARD?keyboard.clone():GameReports.mouse(buttons,0,0,0);}
    }

    public void release() {
        synchronized(lock) {
            dx=dy=wheel=0;motionRevision++;keyboard=new byte[8];buttons=0;
            if(target!=null) {resync();schedule();}
        }
    }

    public void releaseAndClear() {
        Target previous;
        synchronized(lock) {previous=target;setTarget(null);}
        if(previous!=null) synchronized(transport) {
            try {previous.send(KEYBOARD,new byte[8]);previous.send(MOUSE,new byte[4]);}
            catch(RuntimeException ignored) {}
        }
    }

    public void close() {
        synchronized(lock) {closed=true;}
        releaseAndClear();worker.shutdownNow();
    }
}
