package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.atomic.AtomicReference;

public final class VpnRuntimeStatus {

    private static final AtomicReference<VpnLifecycleStatusSnapshot> CURRENT_LIFECYCLE_STATUS = new AtomicReference<>(
        new VpnLifecycleStatusSnapshot(0, 0, 0, VpnLifecycleState.STOPPED, "Stopped", true));

    private VpnRuntimeStatus() {}

    public static VpnLifecycleStatusSnapshot getCurrentRuntimeStatus() {

        return CURRENT_LIFECYCLE_STATUS.get();
    }

    public static boolean publishRuntimeStatusIfNewer(VpnLifecycleStatusSnapshot nextLifecycleStatus) {

        if (!VpnSessionLifecycleManager.canPublishResourceOwnerStatus(nextLifecycleStatus)) {
            return false;
        }

        while (true) {
            VpnLifecycleStatusSnapshot previousLifecycleStatus = CURRENT_LIFECYCLE_STATUS.get();
            if (isOutdatedLifecycleStatus(nextLifecycleStatus, previousLifecycleStatus)) {
                return false;
            }
            if (CURRENT_LIFECYCLE_STATUS.compareAndSet(previousLifecycleStatus, nextLifecycleStatus)) {
                return true;
            }
        }
    }

    public static boolean canStartNewVpnSession() {

        return getCurrentRuntimeStatus().canStartFromLifecycleSnapshot() && VpnSessionLifecycleManager.areVpnResourcesAvailable();
    }

    private static boolean isOutdatedLifecycleStatus(VpnLifecycleStatusSnapshot nextLifecycleStatus,
            VpnLifecycleStatusSnapshot previousLifecycleStatus) {

        return nextLifecycleStatus.serviceOwnerId < previousLifecycleStatus.serviceOwnerId
            || (nextLifecycleStatus.serviceOwnerId == previousLifecycleStatus.serviceOwnerId
                && nextLifecycleStatus.statusRevision <= previousLifecycleStatus.statusRevision);
    }
}
