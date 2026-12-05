package com.chad.laptopreplacement.gestures;

final class TrackpadPinchZoomGesture {
    static void move(TrackpadTouchState state,float span) {
        state.zoomCarry+=(span-state.previousSpan)/(32f*state.density);
        if(Math.abs(state.zoomCarry)>=1) {
            state.mouse.zoomStep(state.zoomCarry>0);
            state.zoomCarry-=Math.signum(state.zoomCarry);
        }
    }
}
