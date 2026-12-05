package com.chad.laptopreplacement.gestures;

import static com.chad.laptopreplacement.gestures.TrackpadGestureClassifier.*;

final class TrackpadSwipeGesture {
    private static final int ALT_MODIFIER = 4;
    private static final int SHIFT_MODIFIER = 2;
    private static final int WINDOWS_MODIFIER = 8;
    private static final int CONTROL_AND_WINDOWS_MODIFIERS = 9;
    private static final int TAB_KEY = 43;
    private static final int D_KEY = 7;
    private static final int LEFT_ARROW_KEY = 80;
    private static final int RIGHT_ARROW_KEY = 79;
    private static final int MINIMUM_SWIPE_DISTANCE_DP = 45;



    static void send(TrackpadTouchState state) {
        int direction = TrackpadGestureClassifier.direction(
                state.horizontalSwipeDistance,
                state.verticalSwipeDistance,
                MINIMUM_SWIPE_DISTANCE_DP * state.density);

        if (direction == SWIPE_NONE || !state.gesture.consumeSwipe()) return;

        if (state.gesture.mode() == TrackpadGestureState.Mode.THREE) {
            sendThreeFingerShortcut(state,direction);
        } else {
            sendFourFingerShortcut(state,direction);
        }
    }



    private static void sendThreeFingerShortcut(TrackpadTouchState state,int direction) {
        if (direction == SWIPE_LEFT || direction == SWIPE_RIGHT) {
            int modifiers = ALT_MODIFIER | (direction == SWIPE_LEFT ? SHIFT_MODIFIER : 0);
            state.bluetoothController.shortcut(modifiers,TAB_KEY);
        } else if (direction == SWIPE_UP) {
            state.bluetoothController.shortcut(WINDOWS_MODIFIER,TAB_KEY);
        } else if (direction == SWIPE_DOWN) {
            state.bluetoothController.shortcut(WINDOWS_MODIFIER,D_KEY);
        }
    }



    private static void sendFourFingerShortcut(TrackpadTouchState state,int direction) {
        if (direction == SWIPE_LEFT) {
            state.bluetoothController.shortcut(CONTROL_AND_WINDOWS_MODIFIERS,LEFT_ARROW_KEY);
        } else if (direction == SWIPE_RIGHT) {
            state.bluetoothController.shortcut(CONTROL_AND_WINDOWS_MODIFIERS,RIGHT_ARROW_KEY);
        } else if (direction == SWIPE_UP) {
            state.bluetoothController.shortcut(WINDOWS_MODIFIER,TAB_KEY);
        } else if (direction == SWIPE_DOWN) {
            state.bluetoothController.shortcut(WINDOWS_MODIFIER,D_KEY);
        }
    }
}
