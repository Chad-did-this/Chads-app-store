package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadMultiFingerGesture {
    static void add(TrackpadTouchState state, MotionEvent event) {
        state.touchView.removeCallbacks(state.holdToDragCallback);
        if (!state.isMultiFingerGesture) {
            state.hasMultiFingerMoved = state.hasSingleFingerMoved || state.isDragging;
            state.isMultiFingerGesture = true;
        }
        if (state.isDragging) {
            state.bluetoothController.setGestureButton(1,false);
            state.isDragging = false;
        }
        state.previousTapMilliseconds = -1;
        int count = event.getPointerCount();
        state.maximumFingerCount = Math.max(state.maximumFingerCount, count);
        if (count > 4 || state.hasMultiFingerReleased) state.hasMultiFingerMoved = true;
        state.trackedFingerCount = Math.min(count, 4);
        for (int i = 0; i < state.trackedFingerCount; i++) {
            state.trackedFingerIds[i] = event.getPointerId(i);
            state.initialFingerX[i] = event.getX(i);
            state.initialFingerY[i] = event.getY(i);
        }
        state.initialMultiFingerCenterX = state.previousMultiFingerCenterX = (event.getX(0)+event.getX(1))/2f;
        state.initialMultiFingerCenterY = state.previousMultiFingerCenterY = (event.getY(0)+event.getY(1))/2f;
        state.remainingVerticalScroll = state.remainingHorizontalScroll = state.remainingZoomMovement = 0;
        state.twoFingerGestureType = TrackpadGestureClassifier.UNDECIDED;
        state.initialFingerSeparation = state.previousFingerSeparation = (float)Math.hypot(event.getX(0)-event.getX(1),event.getY(0)-event.getY(1));
        state.horizontalSwipeDistance = state.verticalSwipeDistance = 0;
    }




    static void move(TrackpadTouchState state, MotionEvent event) {
        if (state.hasMultiFingerReleased || event.getPointerCount() < 2) return;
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
                if (Math.hypot(dx,dy)>=state.multiFingerMovementThreshold) state.hasMultiFingerMoved=true;
            }
        }
        if (Math.hypot(x-state.initialMultiFingerCenterX,y-state.initialMultiFingerCenterY) >= state.multiFingerMovementThreshold) state.hasMultiFingerMoved = true;
        if ((state.maximumFingerCount == 3 || state.maximumFingerCount == 4) && available == state.maximumFingerCount) {
            state.horizontalSwipeDistance=totalX/available;
            state.verticalSwipeDistance=totalY/available;
        }
        if (state.maximumFingerCount != 2) return;
        float span=(float)Math.hypot(event.getX(first)-event.getX(second),event.getY(first)-event.getY(second));
        if (state.twoFingerGestureType == TrackpadGestureClassifier.UNDECIDED) {
            state.twoFingerGestureType=TrackpadGestureClassifier.classifyTwoFinger((float)Math.hypot(x-state.initialMultiFingerCenterX,y-state.initialMultiFingerCenterY),span-state.initialFingerSeparation,state.multiFingerMovementThreshold);
            if(state.twoFingerGestureType==0) return;
            state.hasMultiFingerMoved=true;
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
