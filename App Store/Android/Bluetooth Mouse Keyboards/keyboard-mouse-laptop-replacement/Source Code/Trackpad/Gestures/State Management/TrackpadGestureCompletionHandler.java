package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadGestureCompletionHandler {
    static void releaseDrag(TrackpadTouchState state) {
        if (!state.isDragging) return;

        state.isDragging = false;
        state.bluetoothController.setGestureButton(1,false);
    }





    static void completeSwipe(TrackpadTouchState state) {
        TrackpadGestureState.Mode mode = state.gesture.mode();
        if (mode == TrackpadGestureState.Mode.THREE || mode == TrackpadGestureState.Mode.FOUR) {
            TrackpadSwipeGesture.send(state);
        }
    }





    static void completeTouch(TrackpadTouchState state,MotionEvent event) {
        if ((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
            TrackpadTouchLifecycle.cancelGesture(state);
            return;
        }

        TrackpadActiveGestureMovement.process(state,event);
        releaseDrag(state);

        int mask = state.gesture.finishTap(event.getEventTime()-state.touchStartedMilliseconds,
                TrackpadTouchState.MAXIMUM_TAP_DURATION_MILLISECONDS);

        if (mask != 0) {
            TrackpadTapToClickGesture.click(state,mask);
            if (mask == 1) {
                state.previousTapMilliseconds = event.getEventTime();
                state.previousTapX = event.getX();
                state.previousTapY = event.getY();
            }
        }
    }
}
