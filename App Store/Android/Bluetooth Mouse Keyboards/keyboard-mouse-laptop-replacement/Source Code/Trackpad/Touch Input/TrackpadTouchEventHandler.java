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
                state.touchView.requestUnbufferedDispatch(event);
                TrackpadTouchLifecycle.startTouch(state,event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (state.isTouchActive) TrackpadMultiFingerGesture.add(state, event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (state.isTouchActive) {
                    if (state.isMultiFingerGesture) TrackpadMultiFingerGesture.move(state, event);
                    else {
                        // One net displacement per delivered event. Historical positions
                        // describe already elapsed time; do not replay them as new reports.
                        TrackpadSingleFingerMovement.sample(state,event.getX(),event.getY(),event.getEventTime(),event.getHistorySize()+1);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (state.isTouchActive && state.isMultiFingerGesture) {
                    TrackpadMultiFingerGesture.move(state, event);
                    if (state.maximumFingerCount == 2 && state.hasMultiFingerMoved && event.getPointerCount()==2) {
                        int remaining=event.getActionIndex()==0?1:0;
                        state.isMultiFingerGesture=false;
                        state.hasMultiFingerReleased=false;
                        state.hasSingleFingerMoved=true;
                        state.previousTouchX=event.getX(remaining);
                        state.previousTouchY=event.getY(remaining);
                        state.cursorMovementCalculator.reset();
                    } else state.hasMultiFingerReleased = true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (state.isTouchActive) TrackpadTouchLifecycle.finishTouch(state,event);
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
        }
        return true;
    }
}
