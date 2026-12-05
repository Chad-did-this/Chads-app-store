package com.chad.laptopreplacement.screen;

public final class VoiceMessageHistoryLimit {
    public static final int MAXIMUM_MESSAGES = 50;





    public static int retainedOldCount(int available,boolean addingMessage) {
        int capacity = MAXIMUM_MESSAGES-(addingMessage ? 1 : 0);
        return Math.max(0,Math.min(available,capacity));
    }
}
