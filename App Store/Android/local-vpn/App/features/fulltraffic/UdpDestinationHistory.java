package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkLimits;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public final class UdpDestinationHistory {

    public enum UdpDestinationAdmissionResult {
        NEW,
        EXISTING,
        FULL
    }

    private final Map<InetSocketAddress, Long> lastContactTimeByDestination = new HashMap<>();
    private final int maximumTrackedDestinations;
    private final long destinationIdleTimeoutNanoseconds;
    private final LongSupplier monotonicClock;

    public UdpDestinationHistory() {

        this(NetworkLimits.UDP_DESTINATION_CAPACITY,
            TimeUnit.MINUTES.toNanos(NetworkLimits.UDP_DESTINATION_IDLE_MINUTES), System::nanoTime);
    }

    public UdpDestinationHistory(int maximumTrackedDestinations, long destinationIdleTimeoutNanoseconds, LongSupplier monotonicClock) {

        if (maximumTrackedDestinations <= 0 || destinationIdleTimeoutNanoseconds <= 0) {
            throw new IllegalArgumentException("Positive UDP history budget required");
        }
        this.maximumTrackedDestinations = maximumTrackedDestinations;
        this.destinationIdleTimeoutNanoseconds = destinationIdleTimeoutNanoseconds;
        this.monotonicClock = monotonicClock;
    }

    public synchronized UdpDestinationAdmissionResult registerOutgoingUdpDestination(InetSocketAddress destinationEndpoint) {

        long currentTimeNanoseconds = monotonicClock.getAsLong();
        removeExpiredDestinationHistory(currentTimeNanoseconds);
        boolean isKnownDestination = lastContactTimeByDestination.containsKey(destinationEndpoint);
        if (!isKnownDestination && lastContactTimeByDestination.size() >= maximumTrackedDestinations) {
            return UdpDestinationAdmissionResult.FULL;
        }
        lastContactTimeByDestination.put(destinationEndpoint, currentTimeNanoseconds);
        return isKnownDestination ? UdpDestinationAdmissionResult.EXISTING : UdpDestinationAdmissionResult.NEW;
    }

    private void removeExpiredDestinationHistory(long currentTimeNanoseconds) {

        lastContactTimeByDestination.entrySet().removeIf(destinationHistoryEntry ->
            currentTimeNanoseconds - destinationHistoryEntry.getValue() >= destinationIdleTimeoutNanoseconds);
    }

    public synchronized boolean acceptReplyFromTrackedDestination(InetSocketAddress destinationEndpoint) {

        long currentTimeNanoseconds = monotonicClock.getAsLong();
        Long lastContactTimeNanoseconds = lastContactTimeByDestination.get(destinationEndpoint);
        if (lastContactTimeNanoseconds == null) {
            return false;
        }
        if (currentTimeNanoseconds - lastContactTimeNanoseconds >= destinationIdleTimeoutNanoseconds) {
            lastContactTimeByDestination.remove(destinationEndpoint);
            return false;
        }
        lastContactTimeByDestination.put(destinationEndpoint, currentTimeNanoseconds);
        return true;
    }
}
