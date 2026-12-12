package com.chads.localvpn.data;

import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class VpnSessionStatistics {

    public static final AtomicLong allowedEventCount = new AtomicLong();
    public static final AtomicLong blockedEventCount = new AtomicLong();
    public static final AtomicLong errorEventCount = new AtomicLong();
    public static final AtomicLong droppedPacketCount = new AtomicLong();
    public static volatile long totalForwardedSentBytes;
    public static volatile long totalForwardedReceivedBytes;
    private static final long[] outcomeCounts = new long[NetworkOutcome.values().length];
    private static final long[] dnsPayloadBytes = new long[DnsPayloadDirection.values().length];
    private static long currentSessionGenerationId;
    private static VpnStatisticsSnapshot.SampleState sampleState = VpnStatisticsSnapshot.SampleState.NOT_STARTED;

    private VpnSessionStatistics() {}

    public static synchronized void resetStatisticsForNewSession(VpnSessionCancellationToken token) {

        currentSessionGenerationId = token.sessionGenerationId;
        sampleState = VpnStatisticsSnapshot.SampleState.LIVE;
        allowedEventCount.set(0);
        blockedEventCount.set(0);
        errorEventCount.set(0);
        droppedPacketCount.set(0);
        totalForwardedSentBytes = 0;
        totalForwardedReceivedBytes = 0;
        Arrays.fill(outcomeCounts, 0);
        Arrays.fill(dnsPayloadBytes, 0);
    }

    public static void recordNetworkOutcome(VpnSessionCancellationToken token, NetworkOutcome outcome) {

        token.runIfActive(() -> {
            synchronized (VpnSessionStatistics.class) {
                if (!isCurrentSession(token)) {
                    return;
                }

                outcomeCounts[outcome.ordinal()]++;

                switch (outcome) {
                    case TCP_CONNECTION_ESTABLISHED:
                    case UDP_DATAGRAM_FORWARDED:
                    case DNS_QUERY_ALLOWED:
                        allowedEventCount.incrementAndGet();
                        break;
                    case IP_RULE_BLOCKED:
                    case PORT_RULE_BLOCKED:
                        outcomeCounts[NetworkOutcome.DESTINATION_BLOCKED.ordinal()]++;
                        blockedEventCount.incrementAndGet();
                        break;
                    case DNS_QUERY_BLOCKED:
                    case DESTINATION_BLOCKED:
                        blockedEventCount.incrementAndGet();
                        break;
                    case DNS_QUERY_FAILED:
                        errorEventCount.incrementAndGet();
                        break;
                    case FIREWALL_PACKET_DROPPED:
                    case UNSUPPORTED_PACKET_DROPPED:
                    case INVALID_UDP_PACKET_DROPPED:
                    case UNEXPECTED_UDP_SOURCE_DROPPED:
                    case POLICY_PACKET_DROPPED:
                    case DNS_QUEUE_PACKET_DROPPED:
                        outcomeCounts[NetworkOutcome.PACKET_DROPPED.ordinal()]++;
                        droppedPacketCount.incrementAndGet();
                        break;
                    case DNS_UPSTREAM_BLOCKED:
                    case DNS_REPLY_WRITTEN:
                        break;
                    case PACKET_DROPPED:
                        droppedPacketCount.incrementAndGet();
                        break;
                }
            }
        });
    }

    public static void recordNetworkFailure(VpnSessionCancellationToken token, NetworkFailureReason reason) {

        if (reason.isExpectedTermination()) {
            return;
        }

        token.runIfActive(() -> {
            synchronized (VpnSessionStatistics.class) {
                if (isCurrentSession(token)) {
                    errorEventCount.incrementAndGet();
                }
            }
        });
    }

    public static void recordDnsReplyWritten(VpnSessionCancellationToken token, int payloadBytes) {

        if (payloadBytes < 0) {
            throw new IllegalArgumentException("Nonnegative DNS reply payload required");
        }

        token.runIfActive(() -> {
            synchronized (VpnSessionStatistics.class) {
                if (isCurrentSession(token)) {
                    outcomeCounts[NetworkOutcome.DNS_REPLY_WRITTEN.ordinal()]++;
                    dnsPayloadBytes[DnsPayloadDirection.CLIENT_REPLY_WRITTEN.ordinal()] += payloadBytes;
                }
            }
        });
    }

    public static void recordDnsPayloadBytes(VpnSessionCancellationToken token, DnsPayloadDirection direction, int bytes) {

        if (bytes < 0) {
            throw new IllegalArgumentException("Nonnegative DNS payload count required");
        }

        token.runIfActive(() -> {
            synchronized (VpnSessionStatistics.class) {
                if (isCurrentSession(token)) {
                    dnsPayloadBytes[direction.ordinal()] += bytes;
                }
            }
        });
    }

    public static void recordNetworkEventStatistics(VpnSessionCancellationToken token, String eventType) {

        switch (eventType) {
            case "ALLOW":
            case "DNS ALLOW":
                recordNetworkOutcome(token, NetworkOutcome.DNS_QUERY_ALLOWED);
                break;
            case "BLOCK":
            case "DNS BLOCK":
                recordNetworkOutcome(token, NetworkOutcome.DNS_QUERY_BLOCKED);
                break;
            case "DROP":
                recordNetworkOutcome(token, NetworkOutcome.PACKET_DROPPED);
                break;
            default:
                if (eventType.contains("ERROR")) {
                    recordNetworkOutcome(token, NetworkOutcome.DNS_QUERY_FAILED);
                }
        }
    }

    public static void updateTransferredByteTotals(VpnSessionCancellationToken token,
            long totalSentBytes, long totalReceivedBytes, boolean isFinalByteCountSample) {

        if (isFinalByteCountSample) {
            storeTransferredByteTotals(token, totalSentBytes, totalReceivedBytes);
        } else {
            token.runIfActive(() -> storeTransferredByteTotals(token, totalSentBytes, totalReceivedBytes));
        }
    }

    private static synchronized void storeTransferredByteTotals(VpnSessionCancellationToken token,
            long totalSentBytes, long totalReceivedBytes) {

        if (!isCurrentSession(token) || sampleState == VpnStatisticsSnapshot.SampleState.FINAL) {
            return;
        }

        totalForwardedSentBytes = totalSentBytes;
        totalForwardedReceivedBytes = totalReceivedBytes;
    }

    public static synchronized void updateFinalDnsPayloadTotals(VpnSessionCancellationToken token,
            long queryBytes, long responseBytes) {

        if (isCurrentSession(token) && sampleState != VpnStatisticsSnapshot.SampleState.FINAL) {
            dnsPayloadBytes[DnsPayloadDirection.UPSTREAM_QUERY.ordinal()] = queryBytes;
            dnsPayloadBytes[DnsPayloadDirection.UPSTREAM_RESPONSE.ordinal()] = responseBytes;
        }
    }

    public static synchronized void updateFinalDnsReplyTotals(VpnSessionCancellationToken token,
            long replyCount, long payloadBytes) {

        if (isCurrentSession(token) && sampleState != VpnStatisticsSnapshot.SampleState.FINAL) {
            outcomeCounts[NetworkOutcome.DNS_REPLY_WRITTEN.ordinal()] = replyCount;
            dnsPayloadBytes[DnsPayloadDirection.CLIENT_REPLY_WRITTEN.ordinal()] = payloadBytes;
        }
    }

    public static synchronized void markStatisticsStopping(VpnSessionCancellationToken token) {

        updateSampleState(token, VpnStatisticsSnapshot.SampleState.STOPPING);
    }

    public static synchronized void markStatisticsIncomplete(VpnSessionCancellationToken token) {

        updateSampleState(token, VpnStatisticsSnapshot.SampleState.INCOMPLETE);
    }

    public static synchronized void markStatisticsFinal(VpnSessionCancellationToken token) {

        updateSampleState(token, VpnStatisticsSnapshot.SampleState.FINAL);
    }

    private static void updateSampleState(VpnSessionCancellationToken token, VpnStatisticsSnapshot.SampleState newState) {

        if (isCurrentSession(token) && sampleState != VpnStatisticsSnapshot.SampleState.FINAL) {
            sampleState = newState;
        }
    }

    private static boolean isCurrentSession(VpnSessionCancellationToken token) {

        return currentSessionGenerationId == token.sessionGenerationId;
    }

    public static synchronized VpnStatisticsSnapshot getStatisticsSnapshot() {

        return new VpnStatisticsSnapshot(currentSessionGenerationId, sampleState, totalForwardedSentBytes,
            totalForwardedReceivedBytes, allowedEventCount.get(), blockedEventCount.get(),
            errorEventCount.get(), droppedPacketCount.get(), outcomeCounts, dnsPayloadBytes);
    }
}
