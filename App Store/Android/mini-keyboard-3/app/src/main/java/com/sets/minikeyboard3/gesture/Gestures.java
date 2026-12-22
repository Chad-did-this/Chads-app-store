package com.sets.minikeyboard3.gesture;
public final class Gestures {
    public static final long HOLD=480, MULTI=300;
    public enum Action { NONE, BAR, MODES, DRAG }
    public static Action taps(int n){return n==2?Action.BAR:Action.NONE;}
    public static Action release(long duration,float distance,float slop){return duration>=HOLD?(distance>slop?Action.DRAG:Action.MODES):Action.NONE;}
    public static boolean canDrag(long duration,float distance,float slop){return duration>=HOLD&&distance>slop;}
}
