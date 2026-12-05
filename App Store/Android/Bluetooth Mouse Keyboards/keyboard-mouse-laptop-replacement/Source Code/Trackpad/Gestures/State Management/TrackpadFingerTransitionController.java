package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadFingerTransitionController {
    static void addFinger(TrackpadTouchState state,MotionEvent event) {
        if (state.gesture.mode() == TrackpadGestureState.Mode.IDLE) return;

        state.touchView.removeCallbacks(state.holdToDragCallback);
        TrackpadGestureCompletionHandler.releaseDrag(state);
        state.previousTapMilliseconds = -1;
        state.gesture.changeFingerCount(event.getPointerCount());
        TrackpadGestureCoordinateReset.rebase(state,event,-1);
    }





    static void removeFinger(TrackpadTouchState state,MotionEvent event) {
        if (state.gesture.mode() == TrackpadGestureState.Mode.IDLE) return;

        if ((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
            TrackpadTouchLifecycle.cancelGesture(state);
            return;
        }

        TrackpadActiveGestureMovement.process(state,event);
        TrackpadGestureCompletionHandler.completeSwipe(state);
        state.gesture.changeFingerCount(event.getPointerCount()-1);
        TrackpadGestureCoordinateReset.rebase(state,event,event.getActionIndex());
    }
}
