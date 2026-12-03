package com.chad.securitycamera.recording;

public final class RecordingStatus {
    public final boolean active;
    public final String message;
    public final String profile;

    public RecordingStatus(boolean active, String message, String profile) {
        this.active = active;
        this.message = message;
        this.profile = profile;
    }
}
