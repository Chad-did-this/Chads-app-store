package com.chad.laptopreplacement.gestures;

import android.os.SystemClock;
import android.view.MotionEvent;

final class TrackpadTouchMoveTimingRecorder {
    static void process(TrackpadTouchState state,MotionEvent event) {
        long received = SystemClock.uptimeMillis();
        long newest = event.getEventTime();
        int historyCount = event.getHistorySize();
        long oldest = historyCount == 0 ? newest : event.getHistoricalEventTime(0);
        long started = System.nanoTime();

        if (state.isMultiFingerGesture) TrackpadMultiFingerGesture.move(state,event);
        else TrackpadSingleFingerMovement.sample(state,event.getX(),event.getY());

        long processing = System.nanoTime()-started;
        state.bluetoothController.noteTouchDispatch(newest*1_000_000L,processing,
                historyCount+1,Math.max(0L,received-oldest),Math.max(0L,received-newest));
    }
}
