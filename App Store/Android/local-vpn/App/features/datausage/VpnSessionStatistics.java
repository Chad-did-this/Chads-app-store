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
    private static long currentSessionGeneration;

    private VpnSessionStatistics() {}

    public static synchronized void begin(VpnSessionCancellationToken sessionCancellationToken) {
        currentSessionGeneration = sessionCancellationToken.id;
        allowed.set(0);
        blocked.set(0);
        errors.set(0);
        dropped.set(0);
        sentBytes = 0;
        receivedBytes = 0;
    }

    public static synchronized void event(VpnSessionCancellationToken sessionCancellationToken, String networkEventType) {
        if (currentSessionGeneration != sessionCancellationToken.id || !sessionCancellationToken.isActive()) {
            return;
        }

        if (networkEventType.equals("BLOCK") || networkEventType.equals("DNS BLOCK")) {
            blocked.incrementAndGet();
        } else if (networkEventType.equals("ALLOW") || networkEventType.equals("DNS ALLOW")) {
            allowed.incrementAndGet();
        } else if (networkEventType.equals("DROP")) {
            dropped.incrementAndGet();
        } else if (networkEventType.contains("ERROR")) {
            errors.incrementAndGet();
        }
    }

    public static synchronized void bytes(VpnSessionCancellationToken sessionCancellationToken, long totalSentBytes, long totalReceivedBytes, boolean isFinalByteCountSample) {
        if (currentSessionGeneration != sessionCancellationToken.id || (!isFinalByteCountSample && !sessionCancellationToken.isActive())) {
            return;
        }

        sentBytes = totalSentBytes;
        receivedBytes = totalReceivedBytes;
    }
}
