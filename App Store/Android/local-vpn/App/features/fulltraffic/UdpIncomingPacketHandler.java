package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.PortUnreachableException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpIncomingPacketHandler implements Runnable {

    private final DatagramSocket upstreamSocket;
    private final UdpDestinationHistory destinationHistory;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final UdpReplyWriter replyWriter;
    private final AtomicLong receivedByteCounter;
    private final Runnable handleRelayFailure;

    public UdpIncomingPacketHandler(DatagramSocket upstreamSocket, UdpDestinationHistory destinationHistory,
            TrafficForwardingPolicy trafficForwardingPolicy, UdpReplyWriter replyWriter, AtomicLong receivedByteCounter, Runnable handleRelayFailure) {
        this.upstreamSocket = upstreamSocket;
        this.destinationHistory = destinationHistory;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.replyWriter = replyWriter;
        this.receivedByteCounter = receivedByteCounter;
        this.handleRelayFailure = handleRelayFailure;
    }

    private static final int UDP_RECEIVE_BUFFER_BYTES = 65535;

    @Override
    public void run() {

        byte[] receiveBuffer = new byte[UDP_RECEIVE_BUFFER_BYTES];

        while (!upstreamSocket.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket upstreamDatagram = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                upstreamSocket.receive(upstreamDatagram);

                forwardReplyFromKnownDestination(upstreamDatagram, receiveBuffer);
            } catch (PortUnreachableException unreachable) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!upstreamSocket.isClosed()) {
                    handleRelayFailure.run();
                    trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }

    private void forwardReplyFromKnownDestination(DatagramPacket upstreamDatagram,
            byte[] receiveBuffer) throws IOException {

        InetSocketAddress replySourceEndpoint = (InetSocketAddress) upstreamDatagram.getSocketAddress();

        if (!destinationHistory.acceptReplyFromTrackedDestination(replySourceEndpoint)) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);

            return;
        }

        byte[] receivedPayload = Arrays.copyOf(receiveBuffer, upstreamDatagram.getLength());

        SocksEndpointAddress sourceEndpoint = new SocksEndpointAddress(
            upstreamDatagram.getAddress(), upstreamDatagram.getPort());

        if (replyWriter.sendSocksUdpReply(sourceEndpoint, receivedPayload)) {

            receivedByteCounter.addAndGet(receivedPayload.length);
        }
    }
}
