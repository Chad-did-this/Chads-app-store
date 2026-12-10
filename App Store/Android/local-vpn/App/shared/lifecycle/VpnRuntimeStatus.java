package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.atomic.AtomicReference;

public final class VpnRuntimeStatus {
    private static final AtomicReference<VpnLifecycleStatusSnapshot> CURRENT = new AtomicReference<>(
        new VpnLifecycleStatusSnapshot(0, 0, 0, VpnLifecycleState.STOPPED, "Stopped", true));

    private VpnRuntimeStatus() {}

    public static VpnLifecycleStatusSnapshot snapshot() {

        return CURRENT.get();
    }

    public static boolean publish(VpnLifecycleStatusSnapshot next) {
        while (true) {
            VpnLifecycleStatusSnapshot previous = CURRENT.get();
            if (next.ownerId < previous.ownerId
                    || (next.ownerId == previous.ownerId && next.revision <= previous.revision)) {
                return false;
            }
            if (CURRENT.compareAndSet(previous, next)) {
                return true;
            }
        }
    }

    public static boolean canStart() {
        return snapshot().canStart() && VpnSessionLifecycleManager.resourcesAvailable();
    }
}
