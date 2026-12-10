package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.atomic.AtomicReference;

public final class VpnRuntimeStatus {
    private static final AtomicReference<LifecycleSnapshot> CURRENT = new AtomicReference<>(
        new LifecycleSnapshot(0, 0, 0, LifecycleState.STOPPED, "Stopped", true));

    private VpnRuntimeStatus() {}

    public static LifecycleSnapshot snapshot() { return CURRENT.get(); }

    public static boolean publish(LifecycleSnapshot next) {
        while (true) {
            LifecycleSnapshot previous = CURRENT.get();
            if (next.ownerId < previous.ownerId
                    || (next.ownerId == previous.ownerId && next.revision <= previous.revision)) {
                return false;
            }
            if (CURRENT.compareAndSet(previous, next)) return true;
        }
    }

    public static boolean canStart() {
        return snapshot().canStart() && SessionLifecycle.resourcesAvailable();
    }
}
