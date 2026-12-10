package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkLimits;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public final class UdpDestinationHistory {
    public enum Admission { NEW, EXISTING, FULL }
    private final Map<InetSocketAddress, Long> endpoints = new HashMap<>();
    private final int capacity;
    private final long idleNanos;
    private final LongSupplier clock;

    public UdpDestinationHistory() { this(NetworkLimits.UDP_DESTINATION_CAPACITY, TimeUnit.MINUTES.toNanos(NetworkLimits.UDP_DESTINATION_IDLE_MINUTES), System::nanoTime); }

    public UdpDestinationHistory(int capacity, long idleNanos, LongSupplier clock) {
        if (capacity <= 0 || idleNanos <= 0) {
            throw new IllegalArgumentException("Positive UDP history budget required");
        }
        this.capacity = capacity;
        this.idleNanos = idleNanos;
        this.clock = clock;
    }

    public synchronized Admission contact(InetSocketAddress endpoint) {
        long now = clock.getAsLong();
        endpoints.entrySet().removeIf(entry -> now - entry.getValue() >= idleNanos);
        boolean existing = endpoints.containsKey(endpoint);
        if (!existing && endpoints.size() >= capacity) {
            return Admission.FULL;
        }
        endpoints.put(endpoint, now);
        return existing ? Admission.EXISTING : Admission.NEW;
    }

    public synchronized boolean acceptReply(InetSocketAddress endpoint) {
        long now = clock.getAsLong();
        Long last = endpoints.get(endpoint);
        if (last == null) {
            return false;
        }
        if (now - last >= idleNanos) {
            endpoints.remove(endpoint);
            return false;
        }
        endpoints.put(endpoint, now);
        return true;
    }
}
