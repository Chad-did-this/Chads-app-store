package com.chads.localvpn.vpn.lifecycle;

public final class VpnLifecycleStatusSnapshot {
    public final long ownerId;
    public final long generation;
    public final long revision;
    public final VpnLifecycleState state;
    public final String message;
    public final boolean resourcesReleased;

    public VpnLifecycleStatusSnapshot(long ownerId, long generation, long revision, VpnLifecycleState state,
            String message, boolean resourcesReleased) {
        this.ownerId = ownerId;
        this.generation = generation;
        this.revision = revision;
        this.state = state;
        this.message = message;
        this.resourcesReleased = resourcesReleased;
    }

    public boolean canStart() {
        return resourcesReleased && isRestartableLifecycleState();
    }

    private boolean isRestartableLifecycleState() {

        return state == VpnLifecycleState.STOPPED || state == VpnLifecycleState.FAILED;
    }
}
