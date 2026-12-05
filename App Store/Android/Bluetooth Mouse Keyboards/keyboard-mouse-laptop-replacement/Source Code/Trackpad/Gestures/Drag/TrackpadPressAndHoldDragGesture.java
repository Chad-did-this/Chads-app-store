package com.chad.laptopreplacement.gestures;

final class TrackpadPressAndHoldDragGesture {
    static void holdStill(TrackpadTouchState state) {
        if (state.gesture.canHoldToDrag() && !state.hasSingleFingerMoved && !state.isDragging && state.bluetoothController.connected()) beginDrag(state);
    }





    static void beginDrag(TrackpadTouchState state) {
        state.gesture.markMovement();
        state.isDragging = true;
        state.bluetoothController.setGestureButton(1, true);
    }
}
