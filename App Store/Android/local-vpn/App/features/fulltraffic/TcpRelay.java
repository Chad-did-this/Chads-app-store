package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public final class TcpRelay {
    private final SocketProtection protection;
    private final TrafficForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent;
    private final AtomicLong received;
    private final SessionResourceRegistry sockets;
    private final int idleMillis;

    public TcpRelay(SocketProtection protection, TrafficForwardingPolicy policy, ExecutorService workers,
            AtomicLong sent, AtomicLong received, SessionResourceRegistry sockets, int idleMillis) {
        this.protection = protection;
        this.policy = policy;
        this.workers = workers;
        this.sent = sent;
        this.received = received;
        this.sockets = sockets;
        this.idleMillis = idleMillis;
    }

    public void run(Socket client, SocksEndpointAddress target, DataOutputStream response) throws IOException {
        try (SessionResourceRegistry.Lease<Socket> owned = sockets.track(new Socket())) {
            Socket upstream = owned.get();
            try {
                if (!protection.protect(upstream)) {
                    policy.failure(NetworkFailureReason.PROTECT_FAILED);
                    LocalSocksServer.reply(response, 1, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                    return;
                }
                upstream.connect(new InetSocketAddress(target.address, target.port), NetworkLimits.TCP_CONNECT_TIMEOUT_MS);
            } catch (IOException error) {
                policy.failure(error instanceof SocketTimeoutException
                    ? NetworkFailureReason.UPSTREAM_CONNECT_TIMEOUT : NetworkFailureReason.UPSTREAM_CONNECT_FAILED);
                int reply = error instanceof NoRouteToHostException ? 3 : 1;
                LocalSocksServer.reply(response, reply, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                return;
            }
            client.setSoTimeout(idleMillis);
            upstream.setSoTimeout(idleMillis);
            try (TcpConnectionProgressMonitor progress = new TcpConnectionProgressMonitor(idleMillis, () -> {
                close(client, upstream);
                policy.failure(NetworkFailureReason.TCP_IDLE_TIMEOUT);
            })) {
                LocalSocksServer.reply(response, 0, new SocksEndpointAddress(upstream.getLocalAddress(), upstream.getLocalPort()));
                policy.event("TCP", target.function toString() { [native code] }());
                Future<?> down = workers.submit(() -> copy(upstream, client, received, progress));
                try {
                    copy(client, upstream, sent, progress);
                    down.get();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failedWorker) {
                    policy.failure(NetworkFailureReason.CONNECTION_IO_FAILED);
                } finally {
                    close(client, upstream);
                    down.cancel(true);
                }
            }
        }
    }

    private void copy(Socket from, Socket to, AtomicLong counter, TcpConnectionProgressMonitor progress) {
        try {
            byte[] buffer = new byte[16384];
            InputStream input = from.getInputStream();
            OutputStream output = to.getOutputStream();
            while (progress.active()) {
                int count;
                try { count = input.read(buffer); }
                catch (SocketTimeoutException quietDirection) {
                    if (progress.active()) continue;
                    return;
                }
                if (count < 0) {
                    to.shutdownOutput();
                    return;
                }
                if (count == 0) continue;
                output.write(buffer, 0, count);
                counter.addAndGet(count);
                progress.transferred();
            }
        } catch (IOException failure) {
            boolean unexpected = progress.active() && !from.isClosed() && !to.isClosed();
            close(from, to);
            if (unexpected) policy.failure(NetworkFailureReason.CONNECTION_IO_FAILED);
        }
    }

    private void close(Socket first, Socket second) {
        boolean incomplete = false;
        try { first.close(); } catch (IOException failure) { incomplete = true; }
        try { second.close(); } catch (IOException failure) { incomplete = true; }
        if (incomplete) policy.failure(NetworkFailureReason.CONNECTION_IO_FAILED);
    }
}
