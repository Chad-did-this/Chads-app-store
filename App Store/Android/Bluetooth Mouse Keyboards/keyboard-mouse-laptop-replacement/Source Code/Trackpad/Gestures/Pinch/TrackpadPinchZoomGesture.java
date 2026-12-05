package com.chad.laptopreplacement.gestures;

final class TrackpadPinchZoomGesture {
    static void move(TrackpadTouchState state,float span) {
        state.remainingZoomMovement+=(span-state.previousFingerSeparation)/(32f*state.density);
        if(Math.abs(state.remainingZoomMovement)>=1) {
            state.bluetoothController.zoomStep(state.remainingZoomMovement>0);
            state.remainingZoomMovement-=Math.signum(state.remainingZoomMovement);
        }
    }
}
