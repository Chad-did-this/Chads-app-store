package com.chads.localvpn.forward;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public final class NetworkDiagnostics {
    private final TrafficForwardingPolicy.Events networkEventListener;
    private final AtomicLongArray failureOccurrenceCounts = new AtomicLongArray(NetworkFailureReason.values().length);
    private final AtomicLong callbackFailures = new AtomicLong();

    public NetworkDiagnostics(TrafficForwardingPolicy.Events networkEventListener) {
        this.networkEventListener = networkEventListener;
    }

    public void recordNetworkFailure(NetworkFailureReason networkFailureReason) {
        long failureOccurrenceCount = failureOccurrenceCounts.incrementAndGet(networkFailureReason.ordinal());

        if (isPowerOfTwoOccurrence(failureOccurrenceCount)) {
            String logSeverityPrefix = networkFailureReason == NetworkFailureReason.EXPECTED_EOF ? "INFO " : "ERROR ";
            recordNetworkEvent(logSeverityPrefix + networkFailureReason.name(), "occurrences=" + failureOccurrenceCount);
        }
    }

    public void recordNetworkEvent(String eventType, String eventDetails) {
        try {
            networkEventListener.recordNetworkEvent(eventType, eventDetails);
        } catch (RuntimeException failedCallback) {
            callbackFailures.incrementAndGet();
        }
    }

    public long getFailureOccurrenceCount(NetworkFailureReason networkFailureReason) {
        return failureOccurrenceCounts.get(networkFailureReason.ordinal());
    }

    public long getEventCallbackFailureCount() {
        return callbackFailures.get();
    }
    private boolean isPowerOfTwoOccurrence(long failureOccurrenceCount) {

        return (failureOccurrenceCount & (failureOccurrenceCount - 1)) == 0;
    }
}
