package com.chad.laptopreplacement.gestures;

final class TrackpadSingleFingerMovement {
    static void sample(TrackpadTouchState state,float x,float y,long timeMs,int samples) {
        long processingStarted=System.nanoTime();
        moveOne(state,x,y);
        state.bluetoothController.noteTouchDispatch(timeMs*1_000_000L,System.nanoTime()-processingStarted,samples,Math.max(0,android.os.SystemClock.uptimeMillis()-timeMs));
    }

    private static void moveOne(TrackpadTouchState state,float x, float y) {
        if (!state.hasSingleFingerMoved && !state.isDragging) {
            if (Math.hypot(x-state.initialTouchX,y-state.initialTouchY) < state.singleFingerMovementThreshold) return;
            state.hasSingleFingerMoved = true;
            state.touchView.removeCallbacks(state.holdToDragCallback);
        }
        state.cursorMovementCalculator.move(x - state.previousTouchX, y - state.previousTouchY);
        state.previousTouchX = x;
        state.previousTouchY = y;
    }
}
