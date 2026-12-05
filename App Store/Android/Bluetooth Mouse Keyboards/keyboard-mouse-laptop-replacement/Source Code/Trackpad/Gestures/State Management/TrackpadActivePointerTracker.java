package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadActivePointerTracker {
    static void capture(TrackpadTouchState state,MotionEvent event,int excludedIndex) {
        state.trackedFingerCount = 0;

        for (int index = 0; index < event.getPointerCount(); index++) {
            if (index == excludedIndex || state.trackedFingerCount == state.trackedFingerIds.length) continue;

            int slot = state.trackedFingerCount++;
            state.trackedFingerIds[slot] = event.getPointerId(index);
            state.initialFingerX[slot] = event.getX(index);
            state.initialFingerY[slot] = event.getY(index);
        }
    }





    static int singleIndex(TrackpadTouchState state,MotionEvent event) {
        return state.trackedFingerCount == 1 ? event.findPointerIndex(state.trackedFingerIds[0]) : -1;
    }





    static boolean allPresent(TrackpadTouchState state,MotionEvent event) {
        if (event.getPointerCount() != state.gesture.activeCount()
                || state.trackedFingerCount != event.getPointerCount()) return false;

        for (int slot = 0; slot < state.trackedFingerCount; slot++) {
            if (event.findPointerIndex(state.trackedFingerIds[slot]) < 0) return false;
        }
        return true;
    }
}
