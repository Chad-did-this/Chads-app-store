package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadTouchLifecycle {
    static void startTouch(TrackpadTouchState state,MotionEvent event) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        TrackpadGestureCompletionHandler.releaseDrag(state);
        state.gesture.begin();
        TrackpadGestureCoordinateReset.rebase(state,event,-1);
        state.touchStartedMilliseconds = event.getEventTime();

        boolean secondTap = state.previousTapMilliseconds >= 0
                && state.touchStartedMilliseconds - state.previousTapMilliseconds <= state.doubleTapTimeoutMilliseconds
                && Math.hypot(state.initialTouchX-state.previousTapX,state.initialTouchY-state.previousTapY) <= state.maximumDoubleTapDistance;

        state.previousTapMilliseconds = -1;
        if (secondTap) TrackpadPressAndHoldDragGesture.beginDrag(state);
        else state.touchView.postDelayed(state.holdToDragCallback,TrackpadTouchState.HOLD_TO_DRAG_DELAY_MILLISECONDS);
    }





    static void finishTouch(TrackpadTouchState state,MotionEvent event) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        TrackpadGestureCompletionHandler.completeTouch(state,event);
        state.trackedFingerCount = 0;
    }





    static void cancelGesture(TrackpadTouchState state) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        TrackpadGestureCompletionHandler.releaseDrag(state);
        state.gesture.cancel();
        state.trackedFingerCount = 0;
        state.hasSingleFingerMoved = false;
        state.cursorMovementCalculator.reset();
        state.remainingVerticalScroll = state.remainingHorizontalScroll = state.remainingZoomMovement = 0;
        state.previousTapMilliseconds = -1;
    }
}
