package com.chad.laptopreplacement.screen;

public final class MouseModeSessionState {
    private boolean foreground;
    private boolean relative = true;
    private boolean mousePage;
    private boolean clutch;
    private boolean connected;

    public void foreground(boolean value) { foreground=value; }
    public void mode(boolean value) { relative=value; }
    public boolean relative() { return relative; }
    public boolean foreground() { return foreground; }
    public void mousePage(boolean value) { mousePage=value; if(!value) clutch=false; }
    public void clutch(boolean value) { clutch=value && mousePage && foreground; }
    public void connected(boolean value) { connected=value; }
    public boolean aimEnabled() { return foreground && relative && mousePage && !clutch && connected; }
    public boolean clutch() { return clutch; }
}
