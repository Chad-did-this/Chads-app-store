package com.chads.localvpn.vpn.lifecycle;

public final class VpnLifecycleStatusSnapshot {

    public final long serviceOwnerId;
    public final long sessionGenerationId;
    public final long statusRevision;
    public final VpnLifecycleState lifecycleState;
    public final String statusMessage;
    public final boolean areSessionResourcesReleased;

    public VpnLifecycleStatusSnapshot(long serviceOwnerId, long sessionGenerationId, long statusRevision, VpnLifecycleState lifecycleState,
            String statusMessage, boolean areSessionResourcesReleased) {
        this.serviceOwnerId = serviceOwnerId;
        this.sessionGenerationId = sessionGenerationId;
        this.statusRevision = statusRevision;
        this.lifecycleState = lifecycleState;
        this.statusMessage = statusMessage;
        this.areSessionResourcesReleased = areSessionResourcesReleased;
    }

    public boolean canStartFromLifecycleSnapshot() {

        return areSessionResourcesReleased && isRestartableLifecycleState();
    }

    private boolean isRestartableLifecycleState() {

        return lifecycleState == VpnLifecycleState.STOPPED || lifecycleState == VpnLifecycleState.FAILED;
    }
}
