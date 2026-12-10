package com.chads.localvpn.forward;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public final class NetworkDiagnostics {
    private final ForwardingPolicy.Events sink;
    private final AtomicLongArray occurrences = new AtomicLongArray(FailureReason.values().length);
    private final AtomicLong callbackFailures = new AtomicLong();

    public NetworkDiagnostics(ForwardingPolicy.Events sink) {
        this.sink = sink;
    }

    public void failure(FailureReason reason) {
        long count = occurrences.incrementAndGet(reason.ordinal());

        if ((count & (count - 1)) == 0) {
            String severity = reason == FailureReason.EXPECTED_EOF ? "INFO " : "ERROR ";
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

    public long occurrences(FailureReason reason) {
        return occurrences.get(reason.ordinal());
    }

    public long callbackFailures() {
        return callbackFailures.get();
    }
}
