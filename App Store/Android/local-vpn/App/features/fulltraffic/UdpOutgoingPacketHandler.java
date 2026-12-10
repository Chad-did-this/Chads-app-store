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
    private final AtomicInteger selectedClientUdpPortNumber;
    private final UdpDestinationHistory destinationHistory;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final UdpReplyWriter replyWriter;
    private final AtomicLong sentByteCounter;
    private final Runnable handleRelayFailure;

    public UdpOutgoingPacketHandler(DatagramSocket clientRelaySocket, DatagramSocket upstreamSocket, AtomicInteger selectedClientUdpPortNumber,
            UdpDestinationHistory destinationHistory, TrafficForwardingPolicy trafficForwardingPolicy, UdpReplyWriter replyWriter,
            AtomicLong sentByteCounter, Runnable handleRelayFailure) {
        this.clientRelaySocket = clientRelaySocket;
        this.upstreamSocket = upstreamSocket;
        this.selectedClientUdpPortNumber = selectedClientUdpPortNumber;
        this.destinationHistory = destinationHistory;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.replyWriter = replyWriter;
        this.sentByteCounter = sentByteCounter;
        this.handleRelayFailure = handleRelayFailure;
    }

    private static final int UDP_RECEIVE_BUFFER_BYTES = 65535;
    private static final int DNS_DESTINATION_PORT = 53;
    private static final int CLIENT_PORT_NOT_SELECTED = 0;

    @Override
    public void run() {

        byte[] receiveBuffer = new byte[UDP_RECEIVE_BUFFER_BYTES];

        while (!clientRelaySocket.isClosed() && !Thread.currentThread().isInterrupted()) {

            try {

                DatagramPacket clientDatagram = new DatagramPacket(receiveBuffer, receiveBuffer.length);

                clientRelaySocket.receive(clientDatagram);

                processOutgoingClientDatagram(clientDatagram, receiveBuffer);

            } catch (PortUnreachableException unreachable) {

                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);

            } catch (IOException | RuntimeException socketFailure) {

                if (!clientRelaySocket.isClosed()) {

                    handleRelayFailure.run();

                    trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }

                return;
            }
        }
    }

    private void processOutgoingClientDatagram(DatagramPacket clientDatagram,
            byte[] receiveBuffer) throws IOException {

        if (!isExpectedClientDatagramSource(clientDatagram)) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);

            return;
        }

        SocksUdpPacket decodedSocksUdpFrame = decodeClientDatagram(clientDatagram, receiveBuffer);

        if (decodedSocksUdpFrame == null) {
            return;
        }

        SocksEndpointAddress destinationEndpoint = decodedSocksUdpFrame.destinationEndpoint;

        if (!trafficForwardingPolicy.isDestinationConnectionAllowed(destinationEndpoint)) {
            return;
        }

        selectedClientUdpPortNumber.compareAndSet(CLIENT_PORT_NOT_SELECTED, clientDatagram.getPort());

        if (isDnsDestination(destinationEndpoint)) {

            resolveDnsAndReturnReply(destinationEndpoint, decodedSocksUdpFrame.udpPayloadBytes);

        } else {

            forwardOrdinaryUdpPayload(destinationEndpoint, decodedSocksUdpFrame.udpPayloadBytes);
        }
    }

    private boolean isDnsDestination(SocksEndpointAddress destinationEndpoint) {

        return destinationEndpoint.endpointPortNumber == DNS_DESTINATION_PORT;
    }

    private boolean isExpectedClientDatagramSource(DatagramPacket clientDatagram) {

        return clientDatagram.getAddress().equals(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS)
            && (selectedClientUdpPortNumber.get() == CLIENT_PORT_NOT_SELECTED
                || clientDatagram.getPort() == selectedClientUdpPortNumber.get());
    }

    private SocksUdpPacket decodeClientDatagram(DatagramPacket clientDatagram, byte[] receiveBuffer) {

        try {

            return SocksUdpPacket.decodeSocksUdpFrame(receiveBuffer, clientDatagram.getLength());

        } catch (IOException malformedFrame) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);

            return null;
        }
    }

    private void resolveDnsAndReturnReply(SocksEndpointAddress destinationEndpoint,
            byte[] dnsQueryBytes) throws IOException {

        byte[] dnsResponseBytes;

        try {

            dnsResponseBytes = trafficForwardingPolicy.resolveDnsQueryWithBlockingRules(dnsQueryBytes);

        } catch (IOException invalidQuery) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);

            return;
        }

        replyWriter.sendSocksUdpReply(destinationEndpoint, dnsResponseBytes);
    }

    private void forwardOrdinaryUdpPayload(SocksEndpointAddress destinationEndpoint,
            byte[] udpPayload) throws IOException {

        InetSocketAddress upstreamDestinationAddress = new InetSocketAddress(
            destinationEndpoint.endpointIpAddress, destinationEndpoint.endpointPortNumber);

        UdpDestinationHistory.UdpDestinationAdmissionResult destinationAdmissionResult =
            destinationHistory.registerOutgoingUdpDestination(upstreamDestinationAddress);

        if (destinationAdmissionResult == UdpDestinationHistory.UdpDestinationAdmissionResult.FULL) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_DESTINATION_FULL);

            trafficForwardingPolicy.recordNetworkEvent("DROP", "UDP destination history full");

            return;
        }

        if (destinationAdmissionResult == UdpDestinationHistory.UdpDestinationAdmissionResult.NEW) {

            trafficForwardingPolicy.recordNetworkEvent("UDP", destinationEndpoint.toString());
        }

        upstreamSocket.send(new DatagramPacket(udpPayload, udpPayload.length, upstreamDestinationAddress));

        sentByteCounter.addAndGet(udpPayload.length);
    }
}
