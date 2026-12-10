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
    private final SocketProtection socketProtection;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final ExecutorService trafficRelayWorkers;
    private final AtomicLong sentByteCounter;
    private final AtomicLong receivedByteCounter;
    private final SessionResourceRegistry upstreamSocketRegistry;
    private final int tcpIdleTimeoutMilliseconds;

    public TcpRelay(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy, ExecutorService trafficRelayWorkers,
            AtomicLong sentByteCounter, AtomicLong receivedByteCounter, SessionResourceRegistry upstreamSocketRegistry, int tcpIdleTimeoutMilliseconds) {
        this.socketProtection = socketProtection;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.trafficRelayWorkers = trafficRelayWorkers;
        this.sentByteCounter = sentByteCounter;
        this.receivedByteCounter = receivedByteCounter;
        this.upstreamSocketRegistry = upstreamSocketRegistry;
        this.tcpIdleTimeoutMilliseconds = tcpIdleTimeoutMilliseconds;
    }

    public void forwardTcpConnection(Socket clientSocket, SocksEndpointAddress destinationEndpoint, DataOutputStream clientResponseOutput) throws IOException {
        try (SessionResourceRegistry.Lease<Socket> registeredUpstreamSocket = upstreamSocketRegistry.registerOwnedSessionResource(new Socket())) {
            Socket upstreamSocket = registeredUpstreamSocket.get();
            try {
                if (!socketProtection.protect(upstreamSocket)) {
                    trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.PROTECT_FAILED);
                    LocalSocksServer.sendSocksProtocolReply(clientResponseOutput, 1, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                    return;
                }
                upstreamSocket.connect(new InetSocketAddress(destinationEndpoint.endpointIpAddress, destinationEndpoint.endpointPortNumber), NetworkLimits.TCP_CONNECT_TIMEOUT_MS);
            } catch (IOException error) {
                trafficForwardingPolicy.recordNetworkFailure(error instanceof SocketTimeoutException
                    ? NetworkFailureReason.UPSTREAM_CONNECT_TIMEOUT : NetworkFailureReason.UPSTREAM_CONNECT_FAILED);
                int reply = error instanceof NoRouteToHostException ? 3 : 1;
                LocalSocksServer.sendSocksProtocolReply(clientResponseOutput, reply, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                return;
            }
            clientSocket.setSoTimeout(tcpIdleTimeoutMilliseconds);
            upstreamSocket.setSoTimeout(tcpIdleTimeoutMilliseconds);
            try (TcpConnectionProgressMonitor connectionProgressMonitor = new TcpConnectionProgressMonitor(tcpIdleTimeoutMilliseconds, () -> {
                closeBothSockets(clientSocket, upstreamSocket);
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.TCP_IDLE_TIMEOUT);
            })) {
                LocalSocksServer.sendSocksProtocolReply(clientResponseOutput, 0, new SocksEndpointAddress(upstreamSocket.getLocalAddress(), upstreamSocket.getLocalPort()));
                trafficForwardingPolicy.recordNetworkEvent("TCP", destinationEndpoint.toString());
                Future<?> downloadTransferTask = trafficRelayWorkers.submit(() -> transferDataBetweenSockets(upstreamSocket, clientSocket, receivedByteCounter, connectionProgressMonitor));
                try {
                    transferDataBetweenSockets(clientSocket, upstreamSocket, sentByteCounter, connectionProgressMonitor);
                    downloadTransferTask.get();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failedWorker) {
                    trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
                } finally {
                    closeBothSockets(clientSocket, upstreamSocket);
                    downloadTransferTask.cancel(true);
                }
            }
        }
    }

    private void transferDataBetweenSockets(Socket sourceSocket, Socket destinationSocket, AtomicLong transferredByteCounter, TcpConnectionProgressMonitor connectionProgressMonitor) {
        try {
            byte[] transferBuffer = new byte[16384];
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
            boolean unexpectedTransferFailure = connectionProgressMonitor.isConnectionProgressMonitorActive() && !sourceSocket.isClosed() && !destinationSocket.isClosed();
            closeBothSockets(sourceSocket, destinationSocket);
            if (unexpectedTransferFailure) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
            }
        }
    }

    private void closeBothSockets(Socket firstSocket, Socket secondSocket) {
        boolean socketCleanupFailed = false;
        try {
            firstSocket.close();
        } catch (IOException failure) {
            socketCleanupFailed = true;
        }

        try {
            secondSocket.close();
        } catch (IOException failure) {
            socketCleanupFailed = true;
        }

        if (socketCleanupFailed) {
            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
        }
    }
}
