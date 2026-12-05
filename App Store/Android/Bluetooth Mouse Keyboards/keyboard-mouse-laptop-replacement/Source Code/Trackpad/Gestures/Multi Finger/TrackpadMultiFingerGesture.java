package com.chad.laptopreplacement.gestures;

import android.view.MotionEvent;

final class TrackpadMultiFingerGesture {
    static void add(TrackpadTouchState state, MotionEvent event) {
        state.view.removeCallbacks(state.hold);
        if (!state.multi) {
            state.multiMoved = state.moved || state.dragging;
            state.multi = true;
        }
        if (state.dragging) {
            state.mouse.setGestureButton(1,false);
            state.dragging = false;
        }
        state.lastTap = -1;
        int count = event.getPointerCount();
        state.maxFingers = Math.max(state.maxFingers, count);
        if (count > 4 || state.multiReleased) state.multiMoved = true;
        state.trackedFingers = Math.min(count, 4);
        for (int i = 0; i < state.trackedFingers; i++) {
            state.multiIds[i] = event.getPointerId(i);
            state.multiStartX[i] = event.getX(i);
            state.multiStartY[i] = event.getY(i);
        }
        state.multiX = state.previousMultiX = (event.getX(0)+event.getX(1))/2f;
        state.multiY = state.previousMultiY = (event.getY(0)+event.getY(1))/2f;
        state.scrollCarry = state.horizontalCarry = state.zoomCarry = 0;
        state.twoFingerMode = 0;
        state.spanStart = state.previousSpan = (float)Math.hypot(event.getX(0)-event.getX(1),event.getY(0)-event.getY(1));
        state.swipeX = state.swipeY = 0;
    }




    static void move(TrackpadTouchState state, MotionEvent event) {
        if (state.multiReleased || event.getPointerCount() < 2) return;
        int first = event.findPointerIndex(state.multiIds[0]);
        int second = event.findPointerIndex(state.multiIds[1]);
        if (first < 0 || second < 0) return;
        float x = (event.getX(first)+event.getX(second))/2f;
        float y = (event.getY(first)+event.getY(second))/2f;
        float totalX=0,totalY=0;
        int available=0;
        for (int i = 0; i < state.trackedFingers; i++) {
            int index = event.findPointerIndex(state.multiIds[i]);
            if (index >= 0) {
                float dx=event.getX(index)-state.multiStartX[i];
                float dy=event.getY(index)-state.multiStartY[i];
                totalX+=dx;
                totalY+=dy;
                available++;
                if (Math.hypot(dx,dy)>=state.multiThreshold) state.multiMoved=true;
            }
        }
        if (Math.hypot(x-state.multiX,y-state.multiY) >= state.multiThreshold) state.multiMoved = true;
        if ((state.maxFingers == 3 || state.maxFingers == 4) && available == state.maxFingers) {
            state.swipeX=totalX/available;
            state.swipeY=totalY/available;
        }
        if (state.maxFingers != 2) return;
        float span=(float)Math.hypot(event.getX(first)-event.getX(second),event.getY(first)-event.getY(second));
        if (state.twoFingerMode==0) {
            state.twoFingerMode=TrackpadGestureClassifier.classifyTwoFinger((float)Math.hypot(x-state.multiX,y-state.multiY),span-state.spanStart,state.multiThreshold);
            if(state.twoFingerMode==0) return;
            state.multiMoved=true;
        }
        if(state.twoFingerMode==2) {
            TrackpadPinchZoomGesture.move(state,span);
        } else {
            TrackpadTwoFingerScrollGesture.move(state,x,y);
        }
        state.previousMultiX=x;
        state.previousMultiY=y;
        state.previousSpan=span;
    }
}
