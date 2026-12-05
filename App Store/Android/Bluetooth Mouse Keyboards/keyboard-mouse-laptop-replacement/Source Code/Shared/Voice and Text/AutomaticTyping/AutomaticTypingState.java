package com.chad.laptopreplacement.screen;

public final class AutomaticTypingState {
    public static final long IDLE_MILLISECONDS = 2000;
    public static final long HOLD_MILLISECONDS = 3000;

    private boolean enabled;
    private boolean active;
    private boolean pending;
    private long lastEdit;





    public boolean enabled() { return enabled; }





    public void setActive(boolean value) {
        active = value;
        pending = false;
    }





    public void setEnabled(boolean value,long now) {
        enabled = value;
        edited(now);
    }





    public void edited(long now) {
        lastEdit = now;
        pending = enabled && active;
    }





    public void cancelPending() { pending = false; }





    public boolean pending() { return pending && enabled && active; }





    public long remaining(long now) {
        return Math.max(0,IDLE_MILLISECONDS-(now-lastEdit));
    }





    public boolean ready(long now) {
        return pending() && remaining(now) == 0;
    }
}
