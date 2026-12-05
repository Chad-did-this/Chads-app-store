package com.chad.laptopreplacement.gestures;

final class TrackpadTapAndDragGesture {
    static void holdStill(TrackpadTouchState state) {
        if (state.touching && !state.multi && !state.moved && !state.dragging && state.mouse.connected()) beginDrag(state);
    }





    static void beginDrag(TrackpadTouchState state) {
        state.dragging = true;
        state.mouse.setGestureButton(1, true);
    }





    static void click(TrackpadTouchState state,int mask) {
        state.mouse.setGestureButton(mask,true);
        state.mouse.setGestureButton(mask,false);
        state.view.performClick();
    }
}
