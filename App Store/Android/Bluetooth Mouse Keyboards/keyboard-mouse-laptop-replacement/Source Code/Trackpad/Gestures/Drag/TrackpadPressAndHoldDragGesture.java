package com.chad.laptopreplacement.gestures;

final class TrackpadPressAndHoldDragGesture {
    static void holdStill(TrackpadTouchState state) {
        if (state.isTouchActive && !state.isMultiFingerGesture && !state.hasSingleFingerMoved && !state.isDragging && state.bluetoothController.connected()) beginDrag(state);
    }





    static void beginDrag(TrackpadTouchState state) {
        state.isDragging = true;
        state.bluetoothController.setGestureButton(1, true);
    }
}
