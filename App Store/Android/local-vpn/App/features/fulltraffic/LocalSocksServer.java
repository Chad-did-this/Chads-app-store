package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.core.resources.ResourceCleanupErrorCollector;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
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

    private final ServerSocket clientConnectionListener;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final String proxyAuthenticationPassword = UUID.randomUUID().toString().replace("-", "");
    private final SessionResourceRegistry upstreamSocketRegistry = new SessionResourceRegistry();
    private final ExecutorService trafficRelayWorkers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_RELAY_WORKERS);
    private final ExecutorService clientConnectionWorkers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_CONTROL_WORKERS);
    private final SocksConnectionAdmission connectionAdmission = new SocksConnectionAdmission(NetworkLimits.SOCKS_SESSION_LIMIT);
    private final Thread connectionAcceptorThread;
    public final AtomicLong forwardedSentByteCount = new AtomicLong();
    public final AtomicLong forwardedReceivedByteCount = new AtomicLong();
    private volatile boolean proxyRunning = true;

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy) throws IOException {
        this(socketProtection, trafficForwardingPolicy, NetworkLimits.TCP_IDLE_TIMEOUT_MS);
    }

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy, int tcpIdleTimeoutMilliseconds) throws IOException {
        if (tcpIdleTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive TCP idle budget required");
        }

        this.trafficForwardingPolicy = trafficForwardingPolicy;

        clientConnectionListener = new ServerSocket(0, NetworkLimits.SOCKS_LISTENER_BACKLOG, LOOPBACK);

        SocksRequestDispatcher requestDispatcher = new SocksRequestDispatcher(
            socketProtection, trafficForwardingPolicy, trafficRelayWorkers, forwardedSentByteCount, forwardedReceivedByteCount, upstreamSocketRegistry, tcpIdleTimeoutMilliseconds);
        SocksClientHandler clientConnectionHandler = new SocksClientHandler(
            new SocksUsernamePasswordAuthenticator(proxyAuthenticationPassword), requestDispatcher, trafficForwardingPolicy, () -> proxyRunning);
        connectionAcceptorThread = new Thread(new SocksConnectionAcceptor(
            clientConnectionListener, clientConnectionWorkers, connectionAdmission, clientConnectionHandler, trafficForwardingPolicy, () -> proxyRunning), "local-socks-listener");
        connectionAcceptorThread.start();
    }

    public int getProxyListeningPort() {
        return clientConnectionListener.getLocalPort();
    }

    public String getProxyAuthenticationPassword() {
        return proxyAuthenticationPassword;
    }

    public boolean isProxyHealthy() {
        return proxyRunning && !clientConnectionListener.isClosed() && connectionAcceptorThread.isAlive();
    }

    static void sendSocksProtocolReply(DataOutputStream clientResponseOutput, int replyCode, SocksEndpointAddress boundEndpoint) throws IOException {
        clientResponseOutput.write(new byte[]{5, (byte) replyCode, 0});
        boundEndpoint.writeSocksEndpointAddress(clientResponseOutput);
        clientResponseOutput.flush();
    }

    public void cancelProxyConnections() throws IOException {
        proxyRunning = false;

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        cleanupErrors.attemptResourceCleanup(clientConnectionListener::close);
        for (Socket clientSocket : connectionAdmission.getAdmittedClientSockets()) {
            cleanupErrors.attemptResourceCleanup(clientSocket::close);
        }
        cleanupErrors.attemptResourceCleanup(upstreamSocketRegistry);
        cleanupErrors.attemptResourceCleanup(trafficForwardingPolicy);
        cleanupErrors.throwCollectedCleanupErrors();
    }

    public void close() throws IOException {
        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        cleanupErrors.attemptResourceCleanup(this::cancelProxyConnections);
        cleanupErrors.attemptResourceCleanup(() -> WorkerShutdownManager.awaitWorkerThreadTermination(connectionAcceptorThread, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        for (Socket clientSocket : connectionAdmission.getAdmittedClientSockets()) {
            cleanupErrors.attemptResourceCleanup(clientSocket::close);
        }
        cleanupErrors.attemptResourceCleanup(() -> WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(clientConnectionWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanupErrors.attemptResourceCleanup(() -> WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(trafficRelayWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanupErrors.attemptResourceCleanup(upstreamSocketRegistry);
        cleanupErrors.attemptResourceCleanup(trafficForwardingPolicy);
        cleanupErrors.throwCollectedCleanupErrors();
    }
}
