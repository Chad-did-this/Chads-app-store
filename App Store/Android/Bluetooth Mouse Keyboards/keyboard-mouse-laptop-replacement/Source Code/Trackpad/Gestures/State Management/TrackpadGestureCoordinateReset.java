package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadGestureCoordinateReset {
    static void rebase(TrackpadTouchState state,MotionEvent event,int excludedIndex) {
        TrackpadActivePointerTracker.capture(state,event,excludedIndex);
        state.cursorMovementCalculator.reset();
        state.remainingVerticalScroll = state.remainingHorizontalScroll = state.remainingZoomMovement = 0;
        state.horizontalSwipeDistance = state.verticalSwipeDistance = 0;
        state.twoFingerGestureType = TrackpadGestureClassifier.UNDECIDED;

        switch (state.gesture.mode()) {
            case SINGLE:
                state.initialTouchX = state.previousTouchX = state.initialFingerX[0];
                state.initialTouchY = state.previousTouchY = state.initialFingerY[0];
                state.hasSingleFingerMoved = !state.gesture.tapEligible();
                break;
            case TWO:
            case THREE:
            case FOUR:
                resetMultiFingerCoordinates(state);
                break;
            default:
                break;
        }
    }





    private static void resetMultiFingerCoordinates(TrackpadTouchState state) {
        state.initialMultiFingerCenterX = state.previousMultiFingerCenterX =
                (state.initialFingerX[0]+state.initialFingerX[1])/2f;
        state.initialMultiFingerCenterY = state.previousMultiFingerCenterY =
                (state.initialFingerY[0]+state.initialFingerY[1])/2f;
        state.initialFingerSeparation = state.previousFingerSeparation = (float)Math.hypot(
                state.initialFingerX[0]-state.initialFingerX[1],
                state.initialFingerY[0]-state.initialFingerY[1]);
    }
}
