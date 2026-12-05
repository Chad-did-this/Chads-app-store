package com.chad.laptopreplacement.gestures;

public final class TrackpadGestureState {
    public enum Mode { IDLE, SINGLE, TWO, THREE, FOUR, UNSUPPORTED }

    private int activeCount;
    private int maximumTapCount;
    private boolean tapEligible;
    private boolean fingerReleased;
    private boolean swipeCompleted;





    public void begin() {
        activeCount = maximumTapCount = 1;
        tapEligible = true;
        fingerReleased = swipeCompleted = false;
    }





    public void changeFingerCount(int count) {
        if (activeCount == 0 || count < 1 || count == activeCount) return;

        if (count < activeCount) fingerReleased = true;
        else if (fingerReleased) tapEligible = false;

        activeCount = count;
        maximumTapCount = Math.max(maximumTapCount,count);
        if (count > 4) tapEligible = false;
    }





    public Mode mode() {
        switch (activeCount) {
            case 0: return Mode.IDLE;
            case 1: return Mode.SINGLE;
            case 2: return Mode.TWO;
            case 3: return Mode.THREE;
            case 4: return Mode.FOUR;
            default: return Mode.UNSUPPORTED;
        }
    }





    public int activeCount() { return activeCount; }





    public void markMovement() { tapEligible = false; }





    public boolean tapEligible() { return tapEligible; }





    public boolean canHoldToDrag() {
        return mode() == Mode.SINGLE && maximumTapCount == 1 && tapEligible && !fingerReleased;
    }





    public boolean consumeSwipe() {
        if (swipeCompleted || (mode() != Mode.THREE && mode() != Mode.FOUR)) return false;

        swipeCompleted = true;
        tapEligible = false;
        return true;
    }





    public int finishTap(long durationMilliseconds,long maximumDurationMilliseconds) {
        int mask = 0;
        if (activeCount == 1 && tapEligible && durationMilliseconds >= 0
                && durationMilliseconds <= maximumDurationMilliseconds) {
            if (maximumTapCount == 1) mask = 1;
            else if (maximumTapCount == 2) mask = 2;
            else if (maximumTapCount == 3) mask = 4;
        }

        cancel();
        return mask;
    }





    public void cancel() {
        activeCount = maximumTapCount = 0;
        tapEligible = fingerReleased = swipeCompleted = false;
    }
}
