package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpRelay {
    private final SocketProtection socketProtection;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final ExecutorService trafficRelayWorkers;
    private final AtomicLong sentByteCounter;
    private final AtomicLong receivedByteCounter;
    private final SessionResourceRegistry upstreamSocketRegistry;

    public UdpRelay(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy, ExecutorService trafficRelayWorkers,
            AtomicLong sentByteCounter, AtomicLong receivedByteCounter, SessionResourceRegistry upstreamSocketRegistry) {
        this.socketProtection = socketProtection;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.trafficRelayWorkers = trafficRelayWorkers;
        this.sentByteCounter = sentByteCounter;
        this.receivedByteCounter = receivedByteCounter;
        this.upstreamSocketRegistry = upstreamSocketRegistry;
    }

    public void runUdpAssociation(Socket clientControlSocket, DataOutputStream clientResponseOutput, int requestedClientPort) throws IOException {
        try (SessionResourceRegistry.Lease<DatagramSocket> registeredLocalSocket = upstreamSocketRegistry.registerOwnedSessionResource(new DatagramSocket(0, LocalSocksServer.LOOPBACK));
             SessionResourceRegistry.Lease<DatagramSocket> registeredRemoteSocket = upstreamSocketRegistry.registerOwnedSessionResource(new DatagramSocket(null))) {
            DatagramSocket clientRelaySocket = registeredLocalSocket.get();
            DatagramSocket upstreamSocket = registeredRemoteSocket.get();
            if (!socketProtection.protect(upstreamSocket)) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.PROTECT_FAILED);
                LocalSocksServer.sendSocksProtocolReply(clientResponseOutput, 1, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                return;
            }
            upstreamSocket.bind(new InetSocketAddress(0));
            AtomicInteger clientPort = new AtomicInteger(requestedClientPort);
            UdpDestinationHistory destinationHistory = new UdpDestinationHistory();
            UdpReplyWriter replyWriter = new UdpReplyWriter(clientRelaySocket, clientPort, trafficForwardingPolicy);
            Runnable handleRelayFailure = () -> closeSocketsAfterRelayFailure(
                clientRelaySocket, upstreamSocket, clientControlSocket);

            LocalSocksServer.sendSocksProtocolReply(clientResponseOutput, 0, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, clientRelaySocket.getLocalPort()));
            runPacketRelayWorkersUntilControlConnectionCloses(clientControlSocket,
                clientRelaySocket, upstreamSocket, clientPort, destinationHistory,
                replyWriter, handleRelayFailure);
        }
    }

    private void closeSocketsAfterRelayFailure(DatagramSocket clientRelaySocket,
            DatagramSocket upstreamSocket, Socket clientControlSocket) {

        clientRelaySocket.close();

        upstreamSocket.close();

        try {

            clientControlSocket.close();

        } catch (IOException controlSocketCloseFailure) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
        }
    }

    private void runPacketRelayWorkersUntilControlConnectionCloses(Socket clientControlSocket,
            DatagramSocket clientRelaySocket, DatagramSocket upstreamSocket,
            AtomicInteger clientPort, UdpDestinationHistory destinationHistory,
            UdpReplyWriter replyWriter, Runnable handleRelayFailure) throws IOException {

        Future<?> outgoingPacketTask = null;
        Future<?> incomingPacketTask = null;

        try {

            outgoingPacketTask = trafficRelayWorkers.submit(new UdpOutgoingPacketHandler(
                clientRelaySocket, upstreamSocket, clientPort, destinationHistory,
                trafficForwardingPolicy, replyWriter, sentByteCounter, handleRelayFailure));

            incomingPacketTask = trafficRelayWorkers.submit(new UdpIncomingPacketHandler(
                upstreamSocket, destinationHistory, trafficForwardingPolicy, replyWriter,
                receivedByteCounter, handleRelayFailure));

            waitForClientControlConnectionToClose(clientControlSocket);

        } finally {

            clientRelaySocket.close();

            upstreamSocket.close();

            if (outgoingPacketTask != null) {
                outgoingPacketTask.cancel(true);
            }

            if (incomingPacketTask != null) {
                incomingPacketTask.cancel(true);
            }
        }
    }

    private void waitForClientControlConnectionToClose(Socket clientControlSocket) throws IOException {

        while (clientControlSocket.getInputStream().read() != -1) {
        }
    }
}
