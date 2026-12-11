package com.chads.localvpn.data;

import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionStatistics {

    private static final String BLOCKED_EVENT = "BLOCK";
    private static final String BLOCKED_DNS_EVENT = "DNS BLOCK";
    private static final String ALLOWED_EVENT = "ALLOW";
    private static final String ALLOWED_DNS_EVENT = "DNS ALLOW";
    private static final String DROPPED_PACKET_EVENT = "DROP";
    private static final String ERROR_EVENT_MARKER = "ERROR";

    public static final AtomicLong allowedEventCount = new AtomicLong();
    public static final AtomicLong blockedEventCount = new AtomicLong();
    public static final AtomicLong errorEventCount = new AtomicLong();
    public static final AtomicLong droppedPacketCount = new AtomicLong();
    public static volatile long totalForwardedSentBytes;
    public static volatile long totalForwardedReceivedBytes;
    private static long currentSessionGenerationId;

    private VpnSessionStatistics() {}

    public static synchronized void resetStatisticsForNewSession(VpnSessionCancellationToken sessionCancellationToken) {

        currentSessionGenerationId = sessionCancellationToken.sessionGenerationId;
        allowedEventCount.set(0);
        blockedEventCount.set(0);
        errorEventCount.set(0);
        droppedPacketCount.set(0);
        totalForwardedSentBytes = 0;
        totalForwardedReceivedBytes = 0;
    }

    public static synchronized void recordNetworkEventStatistics(VpnSessionCancellationToken sessionCancellationToken, String networkEventType) {

        if (!isCurrentSession(sessionCancellationToken) || !sessionCancellationToken.isActive()) {
            return;
        }

        if (isBlockedTrafficEvent(networkEventType)) {
            blockedEventCount.incrementAndGet();
        } else if (isAllowedTrafficEvent(networkEventType)) {
            allowedEventCount.incrementAndGet();
        } else if (networkEventType.equals(DROPPED_PACKET_EVENT)) {
            droppedPacketCount.incrementAndGet();
        } else if (networkEventType.contains(ERROR_EVENT_MARKER)) {
            errorEventCount.incrementAndGet();
        }
    }

    public static synchronized void updateTransferredByteTotals(VpnSessionCancellationToken sessionCancellationToken,
        long totalSentBytes, long totalReceivedBytes, boolean isFinalByteCountSample) {

        if (!canRecordByteCountSample(sessionCancellationToken, isFinalByteCountSample)) {
            return;
        }

        totalForwardedSentBytes = totalSentBytes;
        totalForwardedReceivedBytes = totalReceivedBytes;
    }

    private static boolean canRecordByteCountSample(VpnSessionCancellationToken sessionCancellationToken,
            boolean isFinalByteCountSample) {

        return isCurrentSession(sessionCancellationToken)
            && (isFinalByteCountSample || sessionCancellationToken.isActive());
    }

    private static boolean isCurrentSession(VpnSessionCancellationToken sessionCancellationToken) {

        return currentSessionGenerationId == sessionCancellationToken.sessionGenerationId;
    }

    private static boolean isBlockedTrafficEvent(String networkEventType) {

        return networkEventType.equals(BLOCKED_EVENT) || networkEventType.equals(BLOCKED_DNS_EVENT);
    }

    private static boolean isAllowedTrafficEvent(String networkEventType) {

        return networkEventType.equals(ALLOWED_EVENT) || networkEventType.equals(ALLOWED_DNS_EVENT);
    }
}
