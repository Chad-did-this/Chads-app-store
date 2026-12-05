package com.chad.laptopreplacement.gestures;

final class TrackpadSingleFingerMovement {
    static void sample(TrackpadTouchState state,float x,float y,long timeMs,int samples) {
        long processingStarted=System.nanoTime();
        moveOne(state,x,y);
        state.mouse.noteTouchDispatch(timeMs*1_000_000L,System.nanoTime()-processingStarted,samples,Math.max(0,android.os.SystemClock.uptimeMillis()-timeMs));
    }

    private static void moveOne(TrackpadTouchState state,float x, float y) {
        if (!state.moved && !state.dragging) {
            if (Math.hypot(x-state.downX,y-state.downY) < state.movementThreshold) return;
            state.moved = true;
            state.view.removeCallbacks(state.hold);
        }
        state.cursor.move(x - state.lastX, y - state.lastY);
        state.lastX = x;
        state.lastY = y;
    }
}
