package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.PortUnreachableException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpOutgoingPacketHandler implements Runnable {
    private final DatagramSocket clientRelaySocket;
    private final DatagramSocket upstreamSocket;
    private final AtomicInteger clientPort;
    private final UdpDestinationHistory destinationHistory;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final UdpReplyWriter replyWriter;
    private final AtomicLong sentByteCounter;
    private final Runnable handleRelayFailure;

    public UdpOutgoingPacketHandler(DatagramSocket clientRelaySocket, DatagramSocket upstreamSocket, AtomicInteger clientPort,
            UdpDestinationHistory destinationHistory, TrafficForwardingPolicy trafficForwardingPolicy, UdpReplyWriter replyWriter,
            AtomicLong sentByteCounter, Runnable handleRelayFailure) {
        this.clientRelaySocket = clientRelaySocket;
        this.upstreamSocket = upstreamSocket;
        this.clientPort = clientPort;
        this.destinationHistory = destinationHistory;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.replyWriter = replyWriter;
        this.sentByteCounter = sentByteCounter;
        this.handleRelayFailure = handleRelayFailure;
    }

    public void run() {
        byte[] receiveBuffer = new byte[65535];
        while (!clientRelaySocket.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket clientDatagram = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                clientRelaySocket.receive(clientDatagram);

                if (!clientDatagram.getAddress().equals(LocalSocksServer.LOOPBACK)
                        || (clientPort.get() != 0 && clientDatagram.getPort() != clientPort.get())) {
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);
                    continue;
                }

                SocksUdpPacket decodedSocksUdpFrame;
                try {
                    decodedSocksUdpFrame = SocksUdpPacket.decode(receiveBuffer, clientDatagram.getLength());
                } catch (IOException malformed) {
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_INVALID_FRAME);
                    continue;
                }

                SocksEndpointAddress destinationEndpoint = decodedSocksUdpFrame.destination;
                if (!trafficForwardingPolicy.isDestinationConnectionAllowed(destinationEndpoint)) {
                    continue;
                }

                clientPort.compareAndSet(0, clientDatagram.getPort());
                if (destinationEndpoint.port == 53) {
                    byte[] dnsResponseBytes;
                    try {
                        dnsResponseBytes = trafficForwardingPolicy.resolveDnsQueryWithBlockingRules(decodedSocksUdpFrame.payload);
                    } catch (IOException invalidQuery) {
                        trafficForwardingPolicy.failure(NetworkFailureReason.UDP_INVALID_FRAME);
                        continue;
                    }
                    replyWriter.send(destinationEndpoint, dnsResponseBytes);
                    continue;
                }
                InetSocketAddress upstreamDestinationAddress = new InetSocketAddress(destinationEndpoint.address, destinationEndpoint.port);
                UdpDestinationHistory.Admission destinationAdmissionResult = destinationHistory.registerOutgoingUdpDestination(upstreamDestinationAddress);
                if (destinationAdmissionResult == UdpDestinationHistory.Admission.FULL) {
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_DESTINATION_FULL);
                    trafficForwardingPolicy.event("DROP", "UDP destination history full");
                    continue;
                }
                if (destinationAdmissionResult == UdpDestinationHistory.Admission.NEW) {
                    trafficForwardingPolicy.event("UDP", destinationEndpoint.toString());
                }

                upstreamSocket.send(new DatagramPacket(decodedSocksUdpFrame.payload, decodedSocksUdpFrame.payload.length, upstreamDestinationAddress));
                sentByteCounter.addAndGet(decodedSocksUdpFrame.payload.length);
            } catch (PortUnreachableException unreachable) {
                trafficForwardingPolicy.failure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!clientRelaySocket.isClosed()) {
                    handleRelayFailure.run();
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }
}
