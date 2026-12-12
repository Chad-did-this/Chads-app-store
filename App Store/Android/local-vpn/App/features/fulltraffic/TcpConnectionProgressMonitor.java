package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.NetworkActivityDeadline;

public final class TcpConnectionProgressMonitor implements AutoCloseable {

    private final NetworkActivityDeadline connectionActivityDeadline;

    public TcpConnectionProgressMonitor(int idleTimeoutMilliseconds, Runnable onConnectionIdleTimeout) {

        connectionActivityDeadline = new NetworkActivityDeadline(idleTimeoutMilliseconds, onConnectionIdleTimeout);
    }

    public void recordSuccessfulDataTransfer() {

        connectionActivityDeadline.recordSuccessfulTraffic();
    }

    public boolean isConnectionProgressMonitorActive() {

        return connectionActivityDeadline.isConnectionActive();
    }

    @Override
    public void close() {

        connectionActivityDeadline.close();
    }
}
