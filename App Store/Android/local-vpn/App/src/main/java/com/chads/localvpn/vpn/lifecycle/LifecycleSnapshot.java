package com.chads.localvpn.vpn.lifecycle;

public final class LifecycleSnapshot {
    public final long ownerId;
    public final long generation;
    public final long revision;
    public final LifecycleState state;
    public final String message;
    public final boolean resourcesReleased;

    public LifecycleSnapshot(long ownerId, long generation, long revision, LifecycleState state,
            String message, boolean resourcesReleased) {
        this.ownerId = ownerId;
        this.generation = generation;
        this.revision = revision;
        this.state = state;
        this.message = message;
        this.resourcesReleased = resourcesReleased;
    }

    public boolean canStart() {
        return resourcesReleased && (state == LifecycleState.STOPPED || state == LifecycleState.FAILED);
    }
}
