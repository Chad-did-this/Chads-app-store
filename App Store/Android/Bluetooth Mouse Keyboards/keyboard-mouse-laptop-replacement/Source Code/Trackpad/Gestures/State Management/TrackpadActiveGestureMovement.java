package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadActiveGestureMovement {
    static void process(TrackpadTouchState state,MotionEvent event) {
        TrackpadGestureState.Mode mode = state.gesture.mode();
        if (mode == TrackpadGestureState.Mode.IDLE || mode == TrackpadGestureState.Mode.UNSUPPORTED) return;

        if (!TrackpadActivePointerTracker.allPresent(state,event)) {
            TrackpadTouchLifecycle.cancelGesture(state);
            return;
        }

        if (mode == TrackpadGestureState.Mode.SINGLE) {
            int index = TrackpadActivePointerTracker.singleIndex(state,event);
            if (index >= 0) TrackpadSingleFingerMovement.sample(state,event.getX(index),event.getY(index));
        } else {
            TrackpadMultiFingerGesture.move(state,event);
        }
    }
}
