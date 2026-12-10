package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.WorkerTermination;
import com.chads.localvpn.core.resources.CleanupFailures;
import com.chads.localvpn.core.resources.OwnedResources;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.data.NetworkLimits;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public final class LocalSocksServer implements AutoCloseable {

    static final InetAddress LOOPBACK;
    static {
        try {
            LOOPBACK = InetAddress.getByName("127.0.0.1");
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private final ServerSocket listener;
    private final ForwardingPolicy policy;
    private final String password = UUID.randomUUID().toString().replace("-", "");
    private final OwnedResources upstreams = new OwnedResources();
    private final ExecutorService workers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_RELAY_WORKERS);
    private final ExecutorService controls = Executors.newFixedThreadPool(NetworkLimits.SOCKS_CONTROL_WORKERS);
    private final SocksConnectionAdmission admission = new SocksConnectionAdmission(NetworkLimits.SOCKS_SESSION_LIMIT);
    private final Thread acceptor;
    public final AtomicLong sent = new AtomicLong();
    public final AtomicLong received = new AtomicLong();
    private volatile boolean active = true;

    public LocalSocksServer(SocketProtection protection, ForwardingPolicy policy) throws IOException {
        this(protection, policy, NetworkLimits.TCP_IDLE_TIMEOUT_MS);
    }

    public LocalSocksServer(SocketProtection protection, ForwardingPolicy policy, int tcpIdleMillis) throws IOException {
        if (tcpIdleMillis <= 0) {
            throw new IllegalArgumentException("Positive TCP idle budget required");
        }

        this.policy = policy;
        listener = new ServerSocket(0, NetworkLimits.SOCKS_LISTENER_BACKLOG, LOOPBACK);

        SocksRequestDispatcher dispatcher = new SocksRequestDispatcher(
            protection, policy, workers, sent, received, upstreams, tcpIdleMillis);
        SocksClientHandler handler = new SocksClientHandler(
            new SocksAuthenticator(password), dispatcher, policy, () -> active);
        acceptor = new Thread(new SocksConnectionAcceptor(
            listener, controls, admission, handler, policy, () -> active), "local-socks-listener");
        acceptor.start();
    }

    public int port() {
        return listener.getLocalPort();
    }

    public String password() {
        return password;
    }

    public boolean healthy() {
        return active && !listener.isClosed() && acceptor.isAlive();
    }

    static void reply(DataOutputStream out, int code, SocksAddress address) throws IOException {
        out.write(new byte[]{5, (byte) code, 0});
        address.write(out);
        out.flush();
    }

    public void cancel() throws IOException {
        active = false;

        CleanupFailures cleanup = new CleanupFailures();
        cleanup.attempt(listener::close);
        for (Socket client : admission.clients()) {
            cleanup.attempt(client::close);
        }
        cleanup.attempt(upstreams);
        cleanup.attempt(policy);
        cleanup.throwIfAny();
    }

    public void close() throws IOException {
        CleanupFailures cleanup = new CleanupFailures();
        cleanup.attempt(this::cancel);
        cleanup.attempt(() -> WorkerTermination.await(acceptor, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        for (Socket client : admission.clients()) {
            cleanup.attempt(client::close);
        }
        cleanup.attempt(() -> WorkerTermination.shutdown(controls, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanup.attempt(() -> WorkerTermination.shutdown(workers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanup.attempt(upstreams);
        cleanup.attempt(policy);
        cleanup.throwIfAny();
    }
}
