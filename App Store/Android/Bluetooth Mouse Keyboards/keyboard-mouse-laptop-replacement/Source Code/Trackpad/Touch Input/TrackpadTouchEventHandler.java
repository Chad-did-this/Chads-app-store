package com.chad.laptopreplacement.gestures;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class TrackpadTouchEventHandler {
    private final TrackpadTouchState state;

    public TrackpadTouchEventHandler(Context context,View view,BluetoothMouseAndKeyboardController mouse) {
        state=new TrackpadTouchState(context,view,mouse);
    }

    public void sensitivity(float value) { state.cursor.sensitivity(value); }

    public void cancelGesture() { TrackpadTouchLifecycle.cancelGesture(state); }





    public boolean onTouchEvent(MotionEvent event) {
        if (!state.mouse.connected()) {
            TrackpadTouchLifecycle.cancelGesture(state);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                state.view.requestUnbufferedDispatch(event);
                TrackpadTouchLifecycle.startTouch(state,event);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (state.touching) TrackpadMultiFingerGesture.add(state, event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (state.touching) {
                    if (state.multi) TrackpadMultiFingerGesture.move(state, event);
                    else {
                        // One net displacement per delivered event. Historical positions
                        // describe already elapsed time; do not replay them as new reports.
                        TrackpadSingleFingerMovement.sample(state,event.getX(),event.getY(),event.getEventTime(),event.getHistorySize()+1);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (state.touching && state.multi) {
                    TrackpadMultiFingerGesture.move(state, event);
                    if (state.maxFingers == 2 && state.multiMoved && event.getPointerCount()==2) {
                        int remaining=event.getActionIndex()==0?1:0;
                        state.multi=false;
                        state.multiReleased=false;
                        state.moved=true;
                        state.lastX=event.getX(remaining);
                        state.lastY=event.getY(remaining);
                        state.cursor.reset();
                    } else state.multiReleased = true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (state.touching) TrackpadTouchLifecycle.finishTouch(state,event);
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
        }
        return true;
    }
}
