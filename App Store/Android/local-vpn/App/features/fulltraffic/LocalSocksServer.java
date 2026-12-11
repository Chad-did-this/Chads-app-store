package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.core.resources.ResourceCleanupErrorCollector;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public final class LocalSocksServer implements AutoCloseable {

    private static final int AUTOMATIC_LISTENING_PORT = 0;

    static final InetAddress LOCAL_SOCKS_PROXY_IPV4_ADDRESS;
    static {
        try {
            LOCAL_SOCKS_PROXY_IPV4_ADDRESS = InetAddress.getByName("127.0.0.1");
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private volatile ServerSocket clientConnectionListener;
    private final SessionResourceRegistry proxyListenerResources = new SessionResourceRegistry();
    private final SocketProtection socketProtection;
    private final int tcpIdleTimeoutMilliseconds;
    private boolean proxyStartRequested;
    private volatile boolean proxyClosed;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final String proxyAuthenticationPassword = UUID.randomUUID().toString().replace("-", "");
    private final SessionResourceRegistry upstreamSocketRegistry = new SessionResourceRegistry();
    private final ExecutorService trafficRelayWorkers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_RELAY_WORKERS);
    private final ExecutorService clientConnectionWorkers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_CONTROL_WORKERS);
    private final SocksConnectionAdmission connectionAdmission = new SocksConnectionAdmission(NetworkLimits.SOCKS_SESSION_LIMIT);
    private Thread connectionAcceptorThread;
    public final AtomicLong forwardedSentByteCount = new AtomicLong();
    public final AtomicLong forwardedReceivedByteCount = new AtomicLong();
    private volatile boolean proxyRunning;

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy) throws IOException {

        this(socketProtection, trafficForwardingPolicy, NetworkLimits.TCP_IDLE_TIMEOUT_MS);
    }

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy,
        int tcpIdleTimeoutMilliseconds) throws IOException {

        if (tcpIdleTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive TCP idle budget required");
        }

        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.socketProtection = socketProtection;
        this.tcpIdleTimeoutMilliseconds = tcpIdleTimeoutMilliseconds;
    }

    public void startProxy() throws IOException {

        if (proxyStartRequested || proxyClosed) {
            throw new IOException("Proxy startup already requested or proxy closed");
        }

        proxyStartRequested = true;
        proxyRunning = true;

        clientConnectionListener = proxyListenerResources.acquireOwnedSessionResource(() -> new ServerSocket(
            AUTOMATIC_LISTENING_PORT, NetworkLimits.SOCKS_LISTENER_BACKLOG, LOCAL_SOCKS_PROXY_IPV4_ADDRESS)).getOwnedResource();

        SocksClientHandler clientConnectionHandler = createClientConnectionHandler(socketProtection, tcpIdleTimeoutMilliseconds);

        connectionAcceptorThread = createConnectionAcceptorThread(clientConnectionHandler);

        connectionAcceptorThread.start();
    }

    private SocksClientHandler createClientConnectionHandler(SocketProtection socketProtection, int tcpIdleTimeoutMilliseconds) {

        SocksRequestDispatcher requestDispatcher = new SocksRequestDispatcher(
            socketProtection, trafficForwardingPolicy, trafficRelayWorkers,
            forwardedSentByteCount, forwardedReceivedByteCount, upstreamSocketRegistry, tcpIdleTimeoutMilliseconds);

        return new SocksClientHandler(
            new SocksUsernamePasswordAuthenticator(proxyAuthenticationPassword),
            requestDispatcher, trafficForwardingPolicy, () -> proxyRunning);
    }

    private Thread createConnectionAcceptorThread(SocksClientHandler clientConnectionHandler) {

        SocksConnectionAcceptor connectionAcceptor = new SocksConnectionAcceptor(
            clientConnectionListener, clientConnectionWorkers, connectionAdmission,
            clientConnectionHandler, trafficForwardingPolicy, () -> proxyRunning);

        return new Thread(connectionAcceptor, "local-socks-listener");
    }

    public int getProxyListeningPort() {

        if (clientConnectionListener == null) {
            throw new IllegalStateException("Proxy listener has not been established");
        }

        return clientConnectionListener.getLocalPort();
    }

    public String getProxyAuthenticationPassword() {

        return proxyAuthenticationPassword;
    }

    public boolean isProxyHealthy() {

        return proxyRunning
            && clientConnectionListener != null
            && !clientConnectionListener.isClosed()
            && connectionAcceptorThread != null
            && connectionAcceptorThread.isAlive();
    }

    public void cancelProxyConnections() throws IOException {

        proxyRunning = false;
        proxyClosed = true;

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        cleanupErrors.attemptResourceCleanup(proxyListenerResources);
        closeAdmittedClientSockets(cleanupErrors);
        cleanupErrors.attemptResourceCleanup(upstreamSocketRegistry);
        cleanupErrors.attemptResourceCleanup(trafficForwardingPolicy);
        cleanupErrors.throwCollectedCleanupErrors();
    }

    private void closeAdmittedClientSockets(ResourceCleanupErrorCollector cleanupErrors) {

        for (Socket clientSocket : connectionAdmission.getAdmittedClientSockets()) {

            cleanupErrors.attemptResourceCleanup(clientSocket::close);
        }
    }

    public void close() throws IOException {

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        cleanupErrors.attemptResourceCleanup(this::cancelProxyConnections);
        if (connectionAcceptorThread != null) {
            cleanupErrors.attemptResourceCleanup(() -> WorkerShutdownManager.awaitWorkerThreadTermination(connectionAcceptorThread,
                NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        }
        closeAdmittedClientSockets(cleanupErrors);
        cleanupErrors.attemptResourceCleanup(() ->
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(clientConnectionWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanupErrors.attemptResourceCleanup(() ->
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(trafficRelayWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        cleanupErrors.attemptResourceCleanup(upstreamSocketRegistry);
        cleanupErrors.attemptResourceCleanup(trafficForwardingPolicy);
        cleanupErrors.throwCollectedCleanupErrors();
    }
}
