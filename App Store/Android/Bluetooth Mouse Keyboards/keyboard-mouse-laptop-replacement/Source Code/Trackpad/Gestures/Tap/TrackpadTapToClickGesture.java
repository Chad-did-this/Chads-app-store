package com.chad.laptopreplacement.gestures;

final class TrackpadTapToClickGesture {
    static void click(TrackpadTouchState state,int mask) {
        state.bluetoothController.setGestureButton(mask,true);
        state.bluetoothController.setGestureButton(mask,false);
        state.touchView.performClick();
    }
}
