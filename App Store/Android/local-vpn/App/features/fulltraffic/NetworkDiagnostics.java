package com.chads.localvpn.forward;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public final class NetworkDiagnostics {
    private final TrafficForwardingPolicy.Events sink;
    private final AtomicLongArray occurrences = new AtomicLongArray(NetworkFailureReason.values().length);
    private final AtomicLong callbackFailures = new AtomicLong();

    public NetworkDiagnostics(TrafficForwardingPolicy.Events sink) {
        this.sink = sink;
    }

    public void failure(NetworkFailureReason reason) {
        long count = occurrences.incrementAndGet(reason.ordinal());

        if ((count & (count - 1)) == 0) {
            String severity = reason == NetworkFailureReason.EXPECTED_EOF ? "INFO " : "ERROR ";
            event(severity + reason.name(), "occurrences=" + count);
        }
    }

    public void event(String kind, String detail) {
        try {
            sink.event(kind, detail);
        } catch (RuntimeException failedCallback) {
            callbackFailures.incrementAndGet();
        }
    }

    public long occurrences(NetworkFailureReason reason) {
        return occurrences.get(reason.ordinal());
    }

    public long callbackFailures() {
        return callbackFailures.get();
    }
}
