package com.chads.localvpn.data;

public final class VpnStatisticsSnapshot {

    public enum SampleState {

        NOT_STARTED,
        LIVE,
        STOPPING,
        FINAL,
        INCOMPLETE
    }

    public final long sessionGenerationId;
    public final SampleState sampleState;
    public final long forwardedSentBytes;
    public final long forwardedReceivedBytes;
    public final long allowedEvents;
    public final long blockedEvents;
    public final long networkErrors;
    public final long droppedPackets;
    private final long[] outcomeCounts;
    private final long[] dnsPayloadBytes;

    VpnStatisticsSnapshot(long sessionGenerationId, SampleState sampleState, long forwardedSentBytes, long forwardedReceivedBytes,
            long allowedEvents, long blockedEvents, long networkErrors, long droppedPackets,
            long[] outcomeCounts, long[] dnsPayloadBytes) {

        this.sessionGenerationId = sessionGenerationId;
        this.sampleState = sampleState;
        this.forwardedSentBytes = forwardedSentBytes;
        this.forwardedReceivedBytes = forwardedReceivedBytes;
        this.allowedEvents = allowedEvents;
        this.blockedEvents = blockedEvents;
        this.networkErrors = networkErrors;
        this.droppedPackets = droppedPackets;
        this.outcomeCounts = outcomeCounts.clone();
        this.dnsPayloadBytes = dnsPayloadBytes.clone();
    }

    public long getOutcomeCount(NetworkOutcome outcome) {

        return outcomeCounts[outcome.ordinal()];
    }

    public long getDnsPayloadBytes(DnsPayloadDirection direction) {

        return dnsPayloadBytes[direction.ordinal()];
    }
}
