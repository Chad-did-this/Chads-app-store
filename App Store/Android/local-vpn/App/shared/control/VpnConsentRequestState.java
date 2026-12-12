package com.chads.localvpn.core.control;

public final class VpnConsentRequestState {

    public static final int NO_REQUEST = 0;
    public static final int ACTIVE_REQUEST = 1;
    public static final int CANCELLED_REQUEST = 2;

    private int requestState;

    public VpnConsentRequestState(int savedRequestState) {

        requestState = savedRequestState == ACTIVE_REQUEST || savedRequestState == CANCELLED_REQUEST
            ? savedRequestState : NO_REQUEST;
    }

    public boolean hasOutstandingRequest() {

        return requestState != NO_REQUEST;
    }

    public void beginRequest() {

        if (hasOutstandingRequest()) {
            throw new IllegalStateException("VPN consent already outstanding");
        }

        requestState = ACTIVE_REQUEST;
    }

    public void cancelRequest() {

        if (hasOutstandingRequest()) {
            requestState = CANCELLED_REQUEST;
        }
    }

    public boolean finishRequest() {

        boolean shouldHandleResult = requestState == ACTIVE_REQUEST;

        requestState = NO_REQUEST;

        return shouldHandleResult;
    }

    public int getSavedRequestState() {

        return requestState;
    }
}
