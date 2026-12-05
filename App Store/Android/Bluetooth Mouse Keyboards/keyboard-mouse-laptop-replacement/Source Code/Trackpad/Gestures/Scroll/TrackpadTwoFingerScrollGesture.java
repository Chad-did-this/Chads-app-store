package com.chad.laptopreplacement.gestures;

final class TrackpadTwoFingerScrollGesture {
    static void move(TrackpadTouchState state,float x,float y) {
        state.scrollCarry+=(y-state.previousMultiY)/(16f*state.density);
        state.horizontalCarry+=(x-state.previousMultiX)/(16f*state.density);
        int vertical=(int)state.scrollCarry, horizontal=(int)state.horizontalCarry;
        state.scrollCarry-=vertical;
        state.horizontalCarry-=horizontal;
        if(vertical!=0) state.mouse.scroll(vertical);
        if(horizontal!=0) state.mouse.horizontalScroll(-horizontal);
    }
}
