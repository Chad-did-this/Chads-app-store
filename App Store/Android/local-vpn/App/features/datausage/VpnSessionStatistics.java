package com.chads.localvpn.data;

import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionStatistics {
    public static final AtomicLong allowed = new AtomicLong();
    public static final AtomicLong blocked = new AtomicLong();
    public static final AtomicLong errors = new AtomicLong();
    public static final AtomicLong dropped = new AtomicLong();
    public static volatile long sentBytes;
    public static volatile long receivedBytes;
    private static long generation;

    private VpnSessionStatistics() {}

    public static synchronized void begin(VpnSessionCancellationToken token) {
        generation = token.id;
        allowed.set(0);
        blocked.set(0);
        errors.set(0);
        dropped.set(0);
        sentBytes = 0;
        receivedBytes = 0;
    }

    public static synchronized void event(VpnSessionCancellationToken token, String kind) {
        if (generation != token.id || !token.isActive()) {
            return;
        }

        if (kind.equals("BLOCK") || kind.equals("DNS BLOCK")) {
            blocked.incrementAndGet();
        } else if (kind.equals("ALLOW") || kind.equals("DNS ALLOW")) {
            allowed.incrementAndGet();
        } else if (kind.equals("DROP")) {
            dropped.incrementAndGet();
        } else if (kind.contains("ERROR")) {
            errors.incrementAndGet();
        }
    }

    public static synchronized void bytes(VpnSessionCancellationToken token, long sent, long received, boolean finalSample) {
        if (generation != token.id || (!finalSample && !token.isActive())) {
            return;
        }

        sentBytes = sent;
        receivedBytes = received;
    }
}
