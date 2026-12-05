package com.chad.laptopreplacement.gestures;

final class TrackpadSingleFingerMovement {
    static void sample(TrackpadTouchState state,float x,float y) {
        if (!state.hasSingleFingerMoved && !state.isDragging) {
            if (Math.hypot(x-state.initialTouchX,y-state.initialTouchY) < state.singleFingerMovementThreshold) return;
            state.hasSingleFingerMoved = true;
            state.gesture.markMovement();
            state.touchView.removeCallbacks(state.holdToDragCallback);
        }
        state.cursorMovementCalculator.move(x - state.previousTouchX, y - state.previousTouchY);
        state.previousTouchX = x;
        state.previousTouchY = y;
    }
}
