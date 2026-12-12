package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.core.resources.ResourceReleaseOperation;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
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
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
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
    private final int udpIdleTimeoutMilliseconds;
    private final int dnsWriteTimeoutMilliseconds;
    private boolean proxyStartRequested;
    private volatile boolean proxyClosed;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final String proxyAuthenticationPassword = UUID.randomUUID().toString().replace("-", "");
    private final SessionResourceRegistry upstreamSocketRegistry = new SessionResourceRegistry();
    private final SessionResourceRegistry workerResources = new SessionResourceRegistry();
    private final ExecutorService trafficRelayWorkers = Executors.newFixedThreadPool(NetworkLimits.SOCKS_RELAY_WORKERS);
    private final ExecutorService clientConnectionWorkers = createConnectionWorkers(NetworkLimits.SOCKS_PENDING_CONNECTION_LIMIT);
    private final ExecutorService activeConnectionWorkers = createConnectionWorkers(NetworkLimits.SOCKS_SESSION_LIMIT);
    private final SocksConnectionAdmission connectionAdmission = new SocksConnectionAdmission(NetworkLimits.SOCKS_PENDING_CONNECTION_LIMIT, NetworkLimits.SOCKS_SESSION_LIMIT);
    private Thread connectionAcceptorThread;
    public final AtomicLong forwardedSentByteCount = new AtomicLong();
    public final AtomicLong forwardedReceivedByteCount = new AtomicLong();
    private volatile boolean proxyRunning;

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy) throws IOException {

        this(socketProtection, trafficForwardingPolicy, NetworkLimits.TCP_IDLE_TIMEOUT_MS);
    }

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy,
        int tcpIdleTimeoutMilliseconds) throws IOException {

        this(socketProtection, trafficForwardingPolicy, tcpIdleTimeoutMilliseconds,
            NetworkLimits.UDP_ASSOCIATION_IDLE_TIMEOUT_MS, NetworkLimits.DNS_TCP_WRITE_TIMEOUT_MS);
    }

    public LocalSocksServer(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy,
            int tcpIdleTimeoutMilliseconds, int udpIdleTimeoutMilliseconds, int dnsWriteTimeoutMilliseconds) throws IOException {

        if (tcpIdleTimeoutMilliseconds <= 0 || udpIdleTimeoutMilliseconds <= 0 || dnsWriteTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive TCP, UDP idle and DNS write budgets required");
        }

        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.socketProtection = socketProtection;
        this.tcpIdleTimeoutMilliseconds = tcpIdleTimeoutMilliseconds;
        this.udpIdleTimeoutMilliseconds = udpIdleTimeoutMilliseconds;
        this.dnsWriteTimeoutMilliseconds = dnsWriteTimeoutMilliseconds;

        workerResources.registerOwnedSessionResource(() -> {
            if (connectionAcceptorThread != null) {
                WorkerShutdownManager.awaitWorkerThreadTermination(connectionAcceptorThread, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
            }
        });
        workerResources.registerOwnedSessionResource(() ->
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(clientConnectionWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        workerResources.registerOwnedSessionResource(() ->
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(activeConnectionWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
        workerResources.registerOwnedSessionResource(() ->
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(trafficRelayWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
    }

    private static ExecutorService createConnectionWorkers(int maximumWorkers) {

        return new ThreadPoolExecutor(maximumWorkers, maximumWorkers, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(maximumWorkers));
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
            forwardedSentByteCount, forwardedReceivedByteCount, upstreamSocketRegistry, tcpIdleTimeoutMilliseconds,
            udpIdleTimeoutMilliseconds, dnsWriteTimeoutMilliseconds, connectionAdmission);

        return new SocksClientHandler(
            new SocksUsernamePasswordAuthenticator(proxyAuthenticationPassword),
            requestDispatcher, trafficForwardingPolicy, () -> proxyRunning, connectionAdmission, activeConnectionWorkers);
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
            && upstreamSocketRegistry.isAcceptingResourceAcquisitions()
            && connectionAdmission.isClientAdmissionHealthy()
            && clientConnectionListener != null
            && !clientConnectionListener.isClosed()
            && connectionAcceptorThread != null
            && connectionAcceptorThread.isAlive();
    }

    public long getUpstreamQueryPayloadBytes() {

        return trafficForwardingPolicy.getUpstreamQueryPayloadBytes();
    }

    public long getUpstreamResponsePayloadBytes() {

        return trafficForwardingPolicy.getUpstreamResponsePayloadBytes();
    }

    public CompletableFuture<Void> requestProxyConnectionCancellation() {

        proxyRunning = false;
        proxyClosed = true;

        return ResourceReleaseOperation.combineReleaseResults(Arrays.asList(
            proxyListenerResources.requestResourceCleanup(),
            connectionAdmission.requestAdmittedClientCleanup(),
            upstreamSocketRegistry.requestResourceCleanup(),
            trafficForwardingPolicy.requestResourceCleanup()));
    }

    public void cancelProxyConnections() throws IOException {

        ResourceReleaseOperation.awaitReleaseCompletion(requestProxyConnectionCancellation(), NetworkLimits.WORKER_STOP_TIMEOUT_MS);
    }

    public void close() throws IOException {

        CompletableFuture<Void> connectionCancellation = requestProxyConnectionCancellation();
        CompletableFuture<Void> workerTermination = workerResources.requestResourceCleanup();

        CompletableFuture<Void> completeCleanup = ResourceReleaseOperation.combineReleaseResults(
            Arrays.asList(connectionCancellation, workerTermination)).thenCompose(ignored -> requestProxyConnectionCancellation());

        ResourceReleaseOperation.awaitReleaseCompletion(completeCleanup, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
    }
}
