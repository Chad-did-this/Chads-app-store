package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadMultiFingerGesture {
    static void move(TrackpadTouchState state, MotionEvent event) {
        if (state.gesture.activeCount() < 2 || state.gesture.activeCount() > 4) return;
        int first = event.findPointerIndex(state.trackedFingerIds[0]);
        int second = event.findPointerIndex(state.trackedFingerIds[1]);
        if (first < 0 || second < 0) return;
        float x = (event.getX(first)+event.getX(second))/2f;
        float y = (event.getY(first)+event.getY(second))/2f;
        float totalX=0,totalY=0;
        int available=0;
        for (int i = 0; i < state.trackedFingerCount; i++) {
            int index = event.findPointerIndex(state.trackedFingerIds[i]);
            if (index >= 0) {
                float dx=event.getX(index)-state.initialFingerX[i];
                float dy=event.getY(index)-state.initialFingerY[i];
                totalX+=dx;
                totalY+=dy;
                available++;
                if (Math.hypot(dx,dy)>=state.multiFingerMovementThreshold) state.gesture.markMovement();
            }
        }
        if (Math.hypot(x-state.initialMultiFingerCenterX,y-state.initialMultiFingerCenterY) >= state.multiFingerMovementThreshold) state.gesture.markMovement();
        if ((state.gesture.activeCount() == 3 || state.gesture.activeCount() == 4) && available == state.gesture.activeCount()) {
            state.horizontalSwipeDistance=totalX/available;
            state.verticalSwipeDistance=totalY/available;
        }
        if (state.gesture.activeCount() != 2) return;
        float span=(float)Math.hypot(event.getX(first)-event.getX(second),event.getY(first)-event.getY(second));
        if (state.twoFingerGestureType == TrackpadGestureClassifier.UNDECIDED) {
            state.twoFingerGestureType=TrackpadGestureClassifier.classifyTwoFinger((float)Math.hypot(x-state.initialMultiFingerCenterX,y-state.initialMultiFingerCenterY),span-state.initialFingerSeparation,state.multiFingerMovementThreshold);
            if(state.twoFingerGestureType==0) return;
            state.gesture.markMovement();
        }
        if(state.twoFingerGestureType == TrackpadGestureClassifier.TWO_FINGER_PINCH) {
            TrackpadPinchZoomGesture.move(state,span);
        } else {
            TrackpadTwoFingerScrollGesture.move(state,x,y);
        }
        state.previousMultiFingerCenterX=x;
        state.previousMultiFingerCenterY=y;
        state.previousFingerSeparation=span;
    }
}
