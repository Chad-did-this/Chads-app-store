package com.chads.localvpn.forward;

import java.util.concurrent.atomic.AtomicLong;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.DnsPayloadDirection;
import java.util.concurrent.atomic.AtomicLongArray;

public final class NetworkDiagnostics {

    private final TrafficForwardingPolicy.NetworkEventListener networkEventListener;
    private final AtomicLongArray failureOccurrenceCounts = new AtomicLongArray(NetworkFailureReason.values().length);
    private final AtomicLong eventCallbackFailureCount = new AtomicLong();

    public NetworkDiagnostics(TrafficForwardingPolicy.NetworkEventListener networkEventListener) {

        this.networkEventListener = networkEventListener;
    }

    public void recordNetworkFailure(NetworkFailureReason networkFailureReason) {

        long failureOccurrenceCount = failureOccurrenceCounts.incrementAndGet(networkFailureReason.ordinal());

        try {
            networkEventListener.recordNetworkFailureOccurrence(networkFailureReason);
        } catch (RuntimeException failedCounterCallback) {
            eventCallbackFailureCount.incrementAndGet();
        }

        if (isPowerOfTwoOccurrence(failureOccurrenceCount)) {
            String logSeverityPrefix = getFailureLogSeverityPrefix(networkFailureReason);
            recordNetworkEvent(logSeverityPrefix + networkFailureReason.name(), "occurrences=" + failureOccurrenceCount);
        }
    }

    public void recordNetworkEvent(String eventType, String eventDetails) {

        try {
            networkEventListener.recordNetworkEvent(eventType, eventDetails);
        } catch (RuntimeException failedCallback) {
            eventCallbackFailureCount.incrementAndGet();
        }
    }

    public void recordNetworkOutcome(NetworkOutcome outcome) {

        try {
            networkEventListener.recordNetworkOutcome(outcome);
        } catch (RuntimeException failedCounterCallback) {
            eventCallbackFailureCount.incrementAndGet();
        }
    }

    public void recordDnsReplyWritten(int payloadBytes) {

        try {
            networkEventListener.recordDnsReplyWritten(payloadBytes);
        } catch (RuntimeException failedCounterCallback) {
            eventCallbackFailureCount.incrementAndGet();
        }
    }

    public void recordGeneratedDnsReplyBytes(int bytes) {

        try {
            networkEventListener.recordDnsPayloadBytes(DnsPayloadDirection.LOCAL_REPLY_GENERATED, bytes);
        } catch (RuntimeException failedCounterCallback) {
            eventCallbackFailureCount.incrementAndGet();
        }
    }

    public long getFailureOccurrenceCount(NetworkFailureReason networkFailureReason) {

        return failureOccurrenceCounts.get(networkFailureReason.ordinal());
    }

    public long getEventCallbackFailureCount() {

        return eventCallbackFailureCount.get();
    }

    private String getFailureLogSeverityPrefix(NetworkFailureReason networkFailureReason) {

        return networkFailureReason.isExpectedTermination() ? "INFO " : "ERROR ";
    }

    private boolean isPowerOfTwoOccurrence(long failureOccurrenceCount) {

        return (failureOccurrenceCount & (failureOccurrenceCount - 1)) == 0;
    }
}
