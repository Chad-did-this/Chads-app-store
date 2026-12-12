package com.chads.localvpn.dns;

import java.io.Closeable;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import com.chads.localvpn.core.concurrency.NetworkDeadlineScheduler;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class DnsQueryDeadline implements AutoCloseable {

    private static final long NANOSECONDS_PER_MILLISECOND = 1_000_000;

    private final long deadlineNanoseconds;
    private final ScheduledFuture<?> scheduledResourceCancellation;

    public DnsQueryDeadline(int queryTimeoutMilliseconds, Closeable queryResources) {

        if (queryTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive DNS deadline required");
        }
        deadlineNanoseconds = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(queryTimeoutMilliseconds);
        scheduledResourceCancellation = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(
            () -> cancelQueryResourcesAtDeadline(queryResources), queryTimeoutMilliseconds, TimeUnit.MILLISECONDS);
    }

    private void cancelQueryResourcesAtDeadline(Closeable queryResources) {

        try {

            if (queryResources instanceof AsyncResourceCleanup) {
                ((AsyncResourceCleanup) queryResources).requestResourceCleanup();
            } else {
                queryResources.close();
            }

        } catch (IOException retainedForOwnerRetry) {
        }
    }

    public boolean hasQueryDeadlineExpired() {

        return deadlineNanoseconds - System.nanoTime() <= 0;
    }

    public int getRemainingQueryTimeMilliseconds() throws SocketTimeoutException {

        long remainingTimeNanoseconds = deadlineNanoseconds - System.nanoTime();
        if (remainingTimeNanoseconds <= 0) {
            throw new SocketTimeoutException("DNS query deadline expired");
        }
        return roundRemainingTimeUpToMilliseconds(remainingTimeNanoseconds);
    }

    private int roundRemainingTimeUpToMilliseconds(long remainingTimeNanoseconds) {

        return (int) Math.min(Integer.MAX_VALUE,
            1 + (remainingTimeNanoseconds - 1) / NANOSECONDS_PER_MILLISECOND);
    }

    public void close() {

        scheduledResourceCancellation.cancel(false);
    }
}
