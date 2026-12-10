package com.chads.localvpn.data;

import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionStatistics {

    public static final AtomicLong allowedEventCount = new AtomicLong();
    public static final AtomicLong blockedEventCount = new AtomicLong();
    public static final AtomicLong errorEventCount = new AtomicLong();
    public static final AtomicLong droppedPacketCount = new AtomicLong();
    public static volatile long sentBytes;
    public static volatile long receivedBytes;
    private static long currentSessionGeneration;

    private VpnSessionStatistics() {}

    public static synchronized void resetStatisticsForNewSession(VpnSessionCancellationToken sessionCancellationToken) {
        currentSessionGeneration = sessionCancellationToken.id;
        allowedEventCount.set(0);
        blockedEventCount.set(0);
        errorEventCount.set(0);
        droppedPacketCount.set(0);
        sentBytes = 0;
        receivedBytes = 0;
    }

    public static synchronized void recordNetworkEventStatistics(VpnSessionCancellationToken sessionCancellationToken, String networkEventType) {
        if (currentSessionGeneration != sessionCancellationToken.id || !sessionCancellationToken.isActive()) {
            return;
        }

        if (networkEventType.equals("BLOCK") || networkEventType.equals("DNS BLOCK")) {
            blockedEventCount.incrementAndGet();
        } else if (networkEventType.equals("ALLOW") || networkEventType.equals("DNS ALLOW")) {
            allowedEventCount.incrementAndGet();
        } else if (networkEventType.equals("DROP")) {
            droppedPacketCount.incrementAndGet();
        } else if (networkEventType.contains("ERROR")) {
            errorEventCount.incrementAndGet();
        }
    }

    public static synchronized void updateTransferredByteTotals(VpnSessionCancellationToken sessionCancellationToken, long totalSentBytes, long totalReceivedBytes, boolean isFinalByteCountSample) {
        if (currentSessionGeneration != sessionCancellationToken.id || (!isFinalByteCountSample && !sessionCancellationToken.isActive())) {
            return;
        }

        sentBytes = totalSentBytes;
        receivedBytes = totalReceivedBytes;
    }
}
