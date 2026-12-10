package com.chads.localvpn.dns;

import java.io.Closeable;
import com.chads.localvpn.core.concurrency.NetworkDeadlineScheduler;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class DnsQueryDeadline implements AutoCloseable {
    private final long expires;
    private final ScheduledFuture<?> cancellation;

    public DnsQueryDeadline(int budgetMillis, Closeable resources) {
        if (budgetMillis <= 0) {
            throw new IllegalArgumentException("Positive DNS deadline required");
        }
        expires = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(budgetMillis);
        cancellation = NetworkDeadlineScheduler.schedule(() -> {
            try { resources.close(); }
            catch (IOException retainedForOwnerRetry) {}
        }, budgetMillis, TimeUnit.MILLISECONDS);
    }

    public boolean expired() {

        return expires - System.nanoTime() <= 0;
    }

    public int remainingMillis() throws SocketTimeoutException {
        long remaining = expires - System.nanoTime();
        if (remaining <= 0) {
            throw new SocketTimeoutException("DNS query deadline expired");
        }
        return (int) Math.min(Integer.MAX_VALUE, 1 + (remaining - 1) / 1_000_000);
    }

    public void close() { cancellation.cancel(false); }
}
