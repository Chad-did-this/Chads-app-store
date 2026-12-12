package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkOutcome;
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
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public final class TcpRelay {

    private static final int TCP_TRANSFER_BUFFER_BYTES = 16384;
    private static final int SOCKS_CONNECTION_SUCCEEDED = 0;
    private static final int SOCKS_GENERAL_FAILURE = 1;
    private static final int SOCKS_NETWORK_UNREACHABLE = 3;
    private static final int NO_BOUND_PORT = 0;

    private final SocketProtection socketProtection;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final ExecutorService trafficRelayWorkers;
    private final AtomicLong sentByteCounter;
    private final AtomicLong receivedByteCounter;
    private final SessionResourceRegistry upstreamSocketRegistry;
    private final int tcpIdleTimeoutMilliseconds;
    private final Function<Socket, CompletableFuture<Void>> requestClientCancellation;

    public TcpRelay(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy, ExecutorService trafficRelayWorkers,
            AtomicLong sentByteCounter, AtomicLong receivedByteCounter, SessionResourceRegistry upstreamSocketRegistry, int tcpIdleTimeoutMilliseconds,
            Function<Socket, CompletableFuture<Void>> requestClientCancellation) {
        this.socketProtection = socketProtection;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.trafficRelayWorkers = trafficRelayWorkers;
        this.sentByteCounter = sentByteCounter;
        this.receivedByteCounter = receivedByteCounter;
        this.upstreamSocketRegistry = upstreamSocketRegistry;
        this.tcpIdleTimeoutMilliseconds = tcpIdleTimeoutMilliseconds;
        this.requestClientCancellation = requestClientCancellation;
    }

    public void forwardTcpConnection(Socket clientSocket, SocksEndpointAddress destinationEndpoint,
            DataOutputStream clientResponseOutput) throws IOException {

        try (SessionResourceRegistry.OwnedResourceLease<Socket> registeredUpstreamSocket =
                upstreamSocketRegistry.acquireOwnedSessionResource(Socket::new)) {

            Socket upstreamSocket = registeredUpstreamSocket.getOwnedResource();

            if (!connectProtectedUpstreamSocket(upstreamSocket, destinationEndpoint, clientResponseOutput)) {
                return;
            }

            clientSocket.setSoTimeout(tcpIdleTimeoutMilliseconds);
            upstreamSocket.setSoTimeout(tcpIdleTimeoutMilliseconds);

            Runnable requestConnectionCancellation = () -> {
                registeredUpstreamSocket.requestResourceCleanup();
                requestClientCancellation.apply(clientSocket);
            };

            forwardConnectedTcpSession(clientSocket, upstreamSocket, destinationEndpoint,
                clientResponseOutput, requestConnectionCancellation);
        }
    }

    private boolean connectProtectedUpstreamSocket(Socket upstreamSocket, SocksEndpointAddress destinationEndpoint,
            DataOutputStream clientResponseOutput) throws IOException {

        try {

            if (!socketProtection.protectSocketFromVpnRouting(upstreamSocket)) {

                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.PROTECT_FAILED);

                sendConnectionFailureReply(clientResponseOutput, SOCKS_GENERAL_FAILURE);

                return false;
            }

            upstreamSocket.connect(
                new InetSocketAddress(destinationEndpoint.endpointIpAddress, destinationEndpoint.endpointPortNumber),
                NetworkLimits.TCP_CONNECT_TIMEOUT_MS);

            return true;

        } catch (IOException connectionFailure) {

            trafficForwardingPolicy.recordNetworkFailure(connectionFailure instanceof SocketTimeoutException
                ? NetworkFailureReason.UPSTREAM_CONNECT_TIMEOUT : NetworkFailureReason.UPSTREAM_CONNECT_FAILED);

            int socksReplyCode = connectionFailure instanceof NoRouteToHostException
                ? SOCKS_NETWORK_UNREACHABLE : SOCKS_GENERAL_FAILURE;

            sendConnectionFailureReply(clientResponseOutput, socksReplyCode);

            return false;
        }
    }

    private void sendConnectionFailureReply(DataOutputStream clientResponseOutput, int socksReplyCode)
            throws IOException {

        SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, socksReplyCode,
            new SocksEndpointAddress(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, NO_BOUND_PORT));
    }

    private void forwardConnectedTcpSession(Socket clientSocket, Socket upstreamSocket,
            SocksEndpointAddress destinationEndpoint, DataOutputStream clientResponseOutput,
            Runnable requestConnectionCancellation) throws IOException {

        try (TcpConnectionProgressMonitor connectionProgressMonitor =
                new TcpConnectionProgressMonitor(tcpIdleTimeoutMilliseconds,
                    () -> handleIdleConnectionTimeout(requestConnectionCancellation))) {

            SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, SOCKS_CONNECTION_SUCCEEDED,
                new SocksEndpointAddress(upstreamSocket.getLocalAddress(), upstreamSocket.getLocalPort()));

            trafficForwardingPolicy.recordNetworkOutcome(NetworkOutcome.TCP_CONNECTION_ESTABLISHED);
            trafficForwardingPolicy.recordNetworkEvent("TCP", destinationEndpoint.toString());

            transferDataInBothDirections(clientSocket, upstreamSocket, connectionProgressMonitor, requestConnectionCancellation);
        }
    }

    private void handleIdleConnectionTimeout(Runnable requestConnectionCancellation) {

        requestConnectionCancellation.run();

        trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.TCP_IDLE_TIMEOUT);
    }

    private void transferDataInBothDirections(Socket clientSocket, Socket upstreamSocket,
            TcpConnectionProgressMonitor connectionProgressMonitor, Runnable requestConnectionCancellation) {

        Future<?> downloadTransferTask = trafficRelayWorkers.submit(() ->
            transferDataBetweenSockets(upstreamSocket, clientSocket, receivedByteCounter, connectionProgressMonitor, requestConnectionCancellation));

        try {

            transferDataBetweenSockets(clientSocket, upstreamSocket, sentByteCounter, connectionProgressMonitor, requestConnectionCancellation);

            downloadTransferTask.get();

        } catch (InterruptedException interrupted) {

            Thread.currentThread().interrupt();

        } catch (ExecutionException failedWorker) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);

        } finally {

            requestConnectionCancellation.run();

            downloadTransferTask.cancel(true);
        }
    }

    private void transferDataBetweenSockets(Socket sourceSocket, Socket destinationSocket, AtomicLong transferredByteCounter,
        TcpConnectionProgressMonitor connectionProgressMonitor, Runnable requestConnectionCancellation) {

        try {
            byte[] transferBuffer = new byte[TCP_TRANSFER_BUFFER_BYTES];
            InputStream sourceInputStream = sourceSocket.getInputStream();
            OutputStream destinationOutputStream = destinationSocket.getOutputStream();
            while (connectionProgressMonitor.isConnectionProgressMonitorActive()) {
                int numberOfBytesRead;
                try {
                    numberOfBytesRead = sourceInputStream.read(transferBuffer);
                } catch (SocketTimeoutException quietDirection) {
                    if (connectionProgressMonitor.isConnectionProgressMonitorActive()) {
                        continue;
                    }

                    return;
                }
                if (numberOfBytesRead < 0) {
                    destinationSocket.shutdownOutput();
                    return;
                }
                if (numberOfBytesRead == 0) {
                    continue;
                }

                destinationOutputStream.write(transferBuffer, 0, numberOfBytesRead);
                transferredByteCounter.addAndGet(numberOfBytesRead);
                connectionProgressMonitor.recordSuccessfulDataTransfer();
            }
        } catch (IOException failure) {
            boolean unexpectedTransferFailure =
                connectionProgressMonitor.isConnectionProgressMonitorActive()
                && !sourceSocket.isClosed()
                && !destinationSocket.isClosed();
            requestConnectionCancellation.run();
            if (unexpectedTransferFailure) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
            }
        }
    }

}
