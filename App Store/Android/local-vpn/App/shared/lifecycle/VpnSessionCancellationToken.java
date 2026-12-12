package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionCancellationToken {

    private static final AtomicLong SESSION_ID_SEQUENCE = new AtomicLong();
    public final long sessionGenerationId = SESSION_ID_SEQUENCE.incrementAndGet();
    private final AtomicBoolean sessionActive = new AtomicBoolean(true);

    public boolean isActive() {

        return sessionActive.get();
    }

    public synchronized void runIfActive(Runnable recordActiveSessionEvent) {

        if (sessionActive.get()) {
            recordActiveSessionEvent.run();
        }
    }

    public synchronized void cancel() {

        sessionActive.set(false);
    }
}
