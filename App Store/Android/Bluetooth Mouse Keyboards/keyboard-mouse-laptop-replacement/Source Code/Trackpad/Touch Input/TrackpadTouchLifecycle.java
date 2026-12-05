package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadTouchLifecycle {
    static void startTouch(TrackpadTouchState state,MotionEvent event) {
        state.view.removeCallbacks(state.hold);
        if (state.dragging) state.mouse.setGestureButton(1,false);
        state.touching = true;
        state.moved = state.dragging = state.multi = state.multiMoved = state.multiReleased = false;
        state.maxFingers = 1;
        state.trackedFingers = 0;
        state.scrollCarry = state.swipeX = state.swipeY = 0;
        state.cursor.reset();
        state.downX = state.lastX = event.getX();
        state.downY = state.lastY = event.getY();
        state.started = event.getEventTime();
        boolean secondTap = state.lastTap >= 0 && state.started - state.lastTap <= state.doubleTapTimeout
                && Math.hypot(state.downX-state.lastTapX, state.downY-state.lastTapY) <= state.doubleTapDistance;
        state.lastTap = -1;
        if (secondTap) TrackpadTapAndDragGesture.beginDrag(state);
        else state.view.postDelayed(state.hold, TrackpadTouchState.HOLD_TIMEOUT);
    }





    static void finishTouch(TrackpadTouchState state,MotionEvent event) {
        state.view.removeCallbacks(state.hold);
        long duration = event.getEventTime()-state.started;
        if (state.multi) {
            if (!state.multiMoved && duration <= TrackpadTouchState.TAP_TIMEOUT && (state.maxFingers == 2 || state.maxFingers == 3)) {
                TrackpadTapAndDragGesture.click(state,state.maxFingers == 2 ? 2 : 4);
            } else if ((state.maxFingers == 3 || state.maxFingers == 4) && state.multiMoved) {
                TrackpadSwipeGesture.send(state);
            }
        } else {
            TrackpadSingleFingerMovement.sample(state,event.getX(),event.getY(),event.getEventTime(),1);
            if (state.dragging) {
                state.mouse.setGestureButton(1,false);
            } else if (!state.moved && duration <= TrackpadTouchState.TAP_TIMEOUT) {
                TrackpadTapAndDragGesture.click(state,1);
                state.lastTap = event.getEventTime();
                state.lastTapX = event.getX();
                state.lastTapY = event.getY();
            }
        }
        state.touching = state.dragging = false;
    }





    static void cancelGesture(TrackpadTouchState state) {
        state.view.removeCallbacks(state.hold);
        if (state.dragging) state.mouse.setGestureButton(1,false);
        state.touching = state.dragging = state.multi = state.multiMoved = state.multiReleased = false;
        state.cursor.reset();
        state.scrollCarry = 0;
        state.lastTap = -1;
    }
}
