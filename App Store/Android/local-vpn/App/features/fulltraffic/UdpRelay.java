package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.NetworkActivityDeadline;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public final class UdpRelay {

    private static final int AUTOMATIC_UDP_PORT = 0;
    private static final int SOCKS_ASSOCIATION_SUCCEEDED = 0;
    private static final int SOCKS_GENERAL_FAILURE = 1;

    private final SocketProtection socketProtection;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final ExecutorService trafficRelayWorkers;
    private final AtomicLong sentByteCounter;
    private final AtomicLong receivedByteCounter;
    private final SessionResourceRegistry upstreamSocketRegistry;
    private final int idleTimeoutMilliseconds;
    private final Function<Socket, CompletableFuture<Void>> requestClientCancellation;

    public UdpRelay(SocketProtection socketProtection, TrafficForwardingPolicy trafficForwardingPolicy,
            ExecutorService trafficRelayWorkers, AtomicLong sentByteCounter, AtomicLong receivedByteCounter,
            SessionResourceRegistry upstreamSocketRegistry, int idleTimeoutMilliseconds,
            Function<Socket, CompletableFuture<Void>> requestClientCancellation) {

        this.socketProtection = socketProtection;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.trafficRelayWorkers = trafficRelayWorkers;
        this.sentByteCounter = sentByteCounter;
        this.receivedByteCounter = receivedByteCounter;
        this.upstreamSocketRegistry = upstreamSocketRegistry;
        this.idleTimeoutMilliseconds = idleTimeoutMilliseconds;
        this.requestClientCancellation = requestClientCancellation;
    }

    public void runUdpAssociation(Socket clientControlSocket, DataOutputStream clientResponseOutput,
            int requestedClientPort) throws IOException {

        try (SessionResourceRegistry.OwnedResourceLease<DatagramSocket> registeredLocalSocket =
                upstreamSocketRegistry.acquireOwnedSessionResource(() ->
                    new DatagramSocket(AUTOMATIC_UDP_PORT, LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS));
             SessionResourceRegistry.OwnedResourceLease<DatagramSocket> registeredRemoteSocket =
                upstreamSocketRegistry.acquireOwnedSessionResource(() -> new DatagramSocket(null))) {

            DatagramSocket clientRelaySocket = registeredLocalSocket.getOwnedResource();
            DatagramSocket upstreamSocket = registeredRemoteSocket.getOwnedResource();
            Runnable requestAssociationCancellation = () -> {
                registeredLocalSocket.requestResourceCleanup();
                registeredRemoteSocket.requestResourceCleanup();
                requestClientCancellation.apply(clientControlSocket);
            };

            if (!prepareProtectedUpstreamSocket(upstreamSocket, clientResponseOutput)) {
                return;
            }

            try (NetworkActivityDeadline activityDeadline = new NetworkActivityDeadline(idleTimeoutMilliseconds, () -> {
                requestAssociationCancellation.run();
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_IDLE_TIMEOUT);
            })) {
                startUdpPacketRelay(clientControlSocket, clientResponseOutput, clientRelaySocket,
                    upstreamSocket, requestedClientPort, activityDeadline, requestAssociationCancellation);
            } finally {
                requestAssociationCancellation.run();
            }
        }
    }

    private boolean prepareProtectedUpstreamSocket(DatagramSocket upstreamSocket,
            DataOutputStream clientResponseOutput) throws IOException {

        if (!socketProtection.protectSocketFromVpnRouting(upstreamSocket)) {
            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.PROTECT_FAILED);
            SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, SOCKS_GENERAL_FAILURE,
                new SocksEndpointAddress(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, AUTOMATIC_UDP_PORT));
            return false;
        }

        upstreamSocket.bind(new InetSocketAddress(AUTOMATIC_UDP_PORT));
        return true;
    }

    private void startUdpPacketRelay(Socket clientControlSocket, DataOutputStream clientResponseOutput,
            DatagramSocket clientRelaySocket, DatagramSocket upstreamSocket, int requestedClientPort,
            NetworkActivityDeadline activityDeadline, Runnable requestAssociationCancellation) throws IOException {

        AtomicInteger selectedClientUdpPortNumber = new AtomicInteger(requestedClientPort);
        UdpDestinationHistory destinationHistory = new UdpDestinationHistory();
        UdpReplyWriter replyWriter = new UdpReplyWriter(clientRelaySocket, selectedClientUdpPortNumber,
            trafficForwardingPolicy, activityDeadline::isConnectionActive, activityDeadline::recordSuccessfulTraffic);

        SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, SOCKS_ASSOCIATION_SUCCEEDED,
            new SocksEndpointAddress(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, clientRelaySocket.getLocalPort()));

        runPacketRelayWorkersUntilControlConnectionCloses(clientControlSocket, clientRelaySocket, upstreamSocket,
            selectedClientUdpPortNumber, destinationHistory, replyWriter, activityDeadline, requestAssociationCancellation);
    }

    private void runPacketRelayWorkersUntilControlConnectionCloses(Socket clientControlSocket,
            DatagramSocket clientRelaySocket, DatagramSocket upstreamSocket, AtomicInteger clientPort,
            UdpDestinationHistory destinationHistory, UdpReplyWriter replyWriter,
            NetworkActivityDeadline activityDeadline, Runnable requestAssociationCancellation) throws IOException {

        Future<?> outgoingPacketTask = null;
        Future<?> incomingPacketTask = null;

        try {
            outgoingPacketTask = trafficRelayWorkers.submit(new UdpOutgoingPacketHandler(
                clientRelaySocket, upstreamSocket, clientPort, destinationHistory, trafficForwardingPolicy,
                replyWriter, sentByteCounter, requestAssociationCancellation,
                activityDeadline::isConnectionActive, activityDeadline::recordSuccessfulTraffic));
            incomingPacketTask = trafficRelayWorkers.submit(new UdpIncomingPacketHandler(
                upstreamSocket, destinationHistory, trafficForwardingPolicy, replyWriter,
                receivedByteCounter, requestAssociationCancellation, activityDeadline::isConnectionActive));
            waitForClientControlConnectionToClose(clientControlSocket);
        } finally {
            activityDeadline.close();
            requestAssociationCancellation.run();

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
