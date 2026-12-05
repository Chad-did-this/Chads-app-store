package com.chad.laptopreplacement.gestures;

public final class TrackpadGestureClassifier {
    public static final int UNDECIDED = 0;
    public static final int TWO_FINGER_SCROLL = 1;
    public static final int TWO_FINGER_PINCH = 2;

    public static final int SWIPE_NONE = 0;
    public static final int SWIPE_LEFT = 1;
    public static final int SWIPE_RIGHT = 2;
    public static final int SWIPE_UP = 3;
    public static final int SWIPE_DOWN = 4;



    public static int classifyTwoFinger(float centerTravel,float separationChange,float threshold) {
        if (Math.abs(separationChange) >= threshold && Math.abs(separationChange) > 1.3f * centerTravel) {
            return TWO_FINGER_PINCH;
        }

        if (centerTravel >= threshold) {
            return TWO_FINGER_SCROLL;
        }

        return UNDECIDED;
    }



    public static int direction(float horizontalDistance,float verticalDistance,float threshold) {
        if (Math.max(Math.abs(horizontalDistance),Math.abs(verticalDistance)) < threshold) {
            return SWIPE_NONE;
        }

        if (Math.abs(horizontalDistance) > Math.abs(verticalDistance)) {
            return horizontalDistance < 0 ? SWIPE_LEFT : SWIPE_RIGHT;
        }

        return verticalDistance < 0 ? SWIPE_UP : SWIPE_DOWN;
    }
}
