package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionCancellationToken {
    private static final AtomicLong SEQUENCE = new AtomicLong();
    public final long id = SEQUENCE.incrementAndGet();
    private final AtomicBoolean active = new AtomicBoolean(true);

    public boolean isActive() {

        return active.get();
    }

    public void cancel() { active.set(false); }
}
