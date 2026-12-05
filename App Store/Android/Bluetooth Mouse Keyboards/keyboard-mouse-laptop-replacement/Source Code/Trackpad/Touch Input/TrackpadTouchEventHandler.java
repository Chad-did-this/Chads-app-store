package com.chad.laptopreplacement.gestures;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class TrackpadTouchEventHandler {
    private final TrackpadTouchState state;

    public TrackpadTouchEventHandler(Context context,View touchView,BluetoothMouseAndKeyboardController bluetoothController) {
        state=new TrackpadTouchState(context,touchView,bluetoothController);
    }

    public void sensitivity(float value) { state.cursorMovementCalculator.sensitivity(value); }

    public void cancelGesture() { TrackpadTouchLifecycle.cancelGesture(state); }





    public boolean onTouchEvent(MotionEvent event) {
        if (!state.bluetoothController.connected()) {
            TrackpadTouchLifecycle.cancelGesture(state);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                TrackpadTouchLifecycle.startTouch(state,event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                TrackpadFingerTransitionController.addFinger(state,event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (state.gesture.mode() != TrackpadGestureState.Mode.IDLE) {
                    TrackpadTouchMoveTimingRecorder.process(state,event);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                TrackpadFingerTransitionController.removeFinger(state,event);
                break;
            case MotionEvent.ACTION_UP:
                if (state.gesture.mode() != TrackpadGestureState.Mode.IDLE) TrackpadTouchLifecycle.finishTouch(state,event);
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
        }
        return true;
    }
}
