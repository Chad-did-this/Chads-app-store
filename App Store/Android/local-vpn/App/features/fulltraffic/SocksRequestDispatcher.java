package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.data.NetworkLimits;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;

final class SocksRequestDispatcher {

    private static final int TCP_CONNECT_COMMAND = 1;
    private static final int UDP_ASSOCIATE_COMMAND = 3;
    private static final int DNS_DESTINATION_PORT = 53;
    private static final int CONNECTION_SUCCEEDED = 0;
    private static final int CONNECTION_BLOCKED_BY_RULE = 2;
    private static final int UNSUPPORTED_COMMAND = 7;
    private static final int NO_SOCKET_READ_TIMEOUT_MILLISECONDS = 0;
    private static final int NO_BOUND_PORT = 0;

    private final SocketProtection socketProtection;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final ExecutorService trafficRelayWorkers;
    private final AtomicLong sentByteCounter;
    private final AtomicLong receivedByteCounter;
    private final SessionResourceRegistry upstreamSocketRegistry;
    private final int tcpIdleTimeoutMilliseconds;
    private final int udpIdleTimeoutMilliseconds;
    private final int dnsWriteTimeoutMilliseconds;
    private final SocksConnectionAdmission connectionAdmission;

    SocksRequestDispatcher(SocketProtection socketProtection,
            TrafficForwardingPolicy trafficForwardingPolicy,
            ExecutorService trafficRelayWorkers, AtomicLong sentByteCounter,
            AtomicLong receivedByteCounter, SessionResourceRegistry upstreamSocketRegistry,
            int tcpIdleTimeoutMilliseconds, int udpIdleTimeoutMilliseconds,
            int dnsWriteTimeoutMilliseconds, SocksConnectionAdmission connectionAdmission) {

        this.socketProtection = socketProtection;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.trafficRelayWorkers = trafficRelayWorkers;
        this.sentByteCounter = sentByteCounter;
        this.receivedByteCounter = receivedByteCounter;
        this.upstreamSocketRegistry = upstreamSocketRegistry;
        this.tcpIdleTimeoutMilliseconds = tcpIdleTimeoutMilliseconds;
        this.udpIdleTimeoutMilliseconds = udpIdleTimeoutMilliseconds;
        this.dnsWriteTimeoutMilliseconds = dnsWriteTimeoutMilliseconds;
        this.connectionAdmission = connectionAdmission;
    }

    void dispatchClientRequest(Socket clientSocket, DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput, SocksProxyRequest clientProxyRequest)
            throws IOException {

        if (clientProxyRequest.commandCode == TCP_CONNECT_COMMAND) {

            handleTcpConnectionRequest(clientSocket, clientRequestInput,
                clientResponseOutput, clientProxyRequest.destinationEndpoint);

        } else if (clientProxyRequest.commandCode == UDP_ASSOCIATE_COMMAND) {

            handleUdpAssociationRequest(clientSocket, clientResponseOutput,
                clientProxyRequest.destinationEndpoint);

        } else {

            sendReplyWithoutBoundPort(clientResponseOutput, UNSUPPORTED_COMMAND);
        }
    }

    private void handleTcpConnectionRequest(Socket clientSocket, DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput, SocksEndpointAddress destinationEndpoint)
            throws IOException {

        if (!trafficForwardingPolicy.isDestinationConnectionAllowed(destinationEndpoint)) {

            sendReplyWithoutBoundPort(clientResponseOutput, CONNECTION_BLOCKED_BY_RULE);
            return;
        }

        if (destinationEndpoint.endpointPortNumber == DNS_DESTINATION_PORT) {

            handleDnsOverTcpConnection(clientSocket, clientRequestInput, clientResponseOutput);

        } else {

            forwardOrdinaryTcpConnection(clientSocket, destinationEndpoint, clientResponseOutput);
        }
    }

    private void handleDnsOverTcpConnection(Socket clientSocket, DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput) throws IOException {

        clientSocket.setSoTimeout(NetworkLimits.DNS_TCP_IDLE_TIMEOUT_MS);

        sendReplyWithoutBoundPort(clientResponseOutput, CONNECTION_SUCCEEDED);

        SocksDnsOverTcpSession.processDnsOverTcpSession(clientRequestInput, clientResponseOutput,
            trafficForwardingPolicy, clientSocket, NetworkLimits.DNS_TCP_FRAME_TIMEOUT_MS, dnsWriteTimeoutMilliseconds,
            () -> connectionAdmission.requestClientConnectionCleanup(clientSocket));
    }

    private void forwardOrdinaryTcpConnection(Socket clientSocket,
            SocksEndpointAddress destinationEndpoint, DataOutputStream clientResponseOutput)
            throws IOException {

        TcpRelay tcpRelay = new TcpRelay(socketProtection, trafficForwardingPolicy,
            trafficRelayWorkers, sentByteCounter, receivedByteCounter,
            upstreamSocketRegistry, tcpIdleTimeoutMilliseconds, connectionAdmission::requestClientConnectionCleanup);

        tcpRelay.forwardTcpConnection(clientSocket, destinationEndpoint, clientResponseOutput);
    }

    private void handleUdpAssociationRequest(Socket clientSocket, DataOutputStream clientResponseOutput,
            SocksEndpointAddress requestedEndpoint) throws IOException {

        clientSocket.setSoTimeout(NO_SOCKET_READ_TIMEOUT_MILLISECONDS);

        UdpRelay udpRelay = new UdpRelay(socketProtection, trafficForwardingPolicy,
            trafficRelayWorkers, sentByteCounter, receivedByteCounter, upstreamSocketRegistry,
            udpIdleTimeoutMilliseconds, connectionAdmission::requestClientConnectionCleanup);

        udpRelay.runUdpAssociation(clientSocket, clientResponseOutput, requestedEndpoint.endpointPortNumber);
    }

    private void sendReplyWithoutBoundPort(DataOutputStream clientResponseOutput, int replyCode)
            throws IOException {

        SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, replyCode,
            new SocksEndpointAddress(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, NO_BOUND_PORT));
    }
}
