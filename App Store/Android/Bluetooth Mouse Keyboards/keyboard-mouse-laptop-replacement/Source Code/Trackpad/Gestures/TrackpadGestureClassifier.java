package com.chad.laptopreplacement.gestures;

public final class TrackpadGestureClassifier {
    public static int classifyTwoFinger(float travel, float spanChange, float threshold) {
        if (Math.abs(spanChange) >= threshold && Math.abs(spanChange) > 1.3f*travel) return 2;
        if (travel >= threshold) return 1;
        return 0;
    }



    public static int direction(float dx,float dy,float threshold) {
        if (Math.max(Math.abs(dx),Math.abs(dy)) < threshold) return 0;
        return Math.abs(dx)>Math.abs(dy) ? (dx<0?1:2) : (dy<0?3:4);
    }
}
