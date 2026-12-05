package com.chad.laptopreplacement.gestures;

final class TrackpadTwoFingerScrollGesture {
    static void move(TrackpadTouchState state,float x,float y) {
        state.remainingVerticalScroll+=(y-state.previousMultiFingerCenterY)/(16f*state.density);
        state.remainingHorizontalScroll+=(x-state.previousMultiFingerCenterX)/(16f*state.density);
        int vertical=(int)state.remainingVerticalScroll, horizontal=(int)state.remainingHorizontalScroll;
        state.remainingVerticalScroll-=vertical;
        state.remainingHorizontalScroll-=horizontal;
        if(vertical!=0) state.bluetoothController.scroll(vertical);
        if(horizontal!=0) state.bluetoothController.horizontalScroll(-horizontal);
    }
}
