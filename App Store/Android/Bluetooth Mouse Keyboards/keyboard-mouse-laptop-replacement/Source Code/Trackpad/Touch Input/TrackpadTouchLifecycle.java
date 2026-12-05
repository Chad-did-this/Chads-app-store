package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadTouchLifecycle {
    static void startTouch(TrackpadTouchState state,MotionEvent event) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        if (state.isDragging) state.bluetoothController.setGestureButton(1,false);
        state.isTouchActive = true;
        state.hasSingleFingerMoved = state.isDragging = state.isMultiFingerGesture = state.hasMultiFingerMoved = state.hasMultiFingerReleased = false;
        state.maximumFingerCount = 1;
        state.trackedFingerCount = 0;
        state.remainingVerticalScroll = state.horizontalSwipeDistance = state.verticalSwipeDistance = 0;
        state.cursorMovementCalculator.reset();
        state.initialTouchX = state.previousTouchX = event.getX();
        state.initialTouchY = state.previousTouchY = event.getY();
        state.touchStartedMilliseconds = event.getEventTime();
        boolean secondTap = state.previousTapMilliseconds >= 0 && state.touchStartedMilliseconds - state.previousTapMilliseconds <= state.doubleTapTimeoutMilliseconds
                && Math.hypot(state.initialTouchX-state.previousTapX, state.initialTouchY-state.previousTapY) <= state.maximumDoubleTapDistance;
        state.previousTapMilliseconds = -1;
        if (secondTap) TrackpadPressAndHoldDragGesture.beginDrag(state);
        else state.touchView.postDelayed(state.holdToDragCallback, TrackpadTouchState.HOLD_TO_DRAG_DELAY_MILLISECONDS);
    }





    static void finishTouch(TrackpadTouchState state,MotionEvent event) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        long duration = event.getEventTime()-state.touchStartedMilliseconds;
        if (state.isMultiFingerGesture) {
            if (!state.hasMultiFingerMoved && duration <= TrackpadTouchState.MAXIMUM_TAP_DURATION_MILLISECONDS && (state.maximumFingerCount == 2 || state.maximumFingerCount == 3)) {
                TrackpadTapToClickGesture.click(state,state.maximumFingerCount == 2 ? 2 : 4);
            } else if ((state.maximumFingerCount == 3 || state.maximumFingerCount == 4) && state.hasMultiFingerMoved) {
                TrackpadSwipeGesture.send(state);
            }
        } else {
            TrackpadSingleFingerMovement.sample(state,event.getX(),event.getY(),event.getEventTime(),1);
            if (state.isDragging) {
                state.bluetoothController.setGestureButton(1,false);
            } else if (!state.hasSingleFingerMoved && duration <= TrackpadTouchState.MAXIMUM_TAP_DURATION_MILLISECONDS) {
                TrackpadTapToClickGesture.click(state,1);
                state.previousTapMilliseconds = event.getEventTime();
                state.previousTapX = event.getX();
                state.previousTapY = event.getY();
            }
        }
        state.isTouchActive = state.isDragging = false;
    }





    static void cancelGesture(TrackpadTouchState state) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        if (state.isDragging) state.bluetoothController.setGestureButton(1,false);
        state.isTouchActive = state.isDragging = state.isMultiFingerGesture = state.hasMultiFingerMoved = state.hasMultiFingerReleased = false;
        state.cursorMovementCalculator.reset();
        state.remainingVerticalScroll = 0;
        state.previousTapMilliseconds = -1;
    }
}
