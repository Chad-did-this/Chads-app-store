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

    public void run() {
        byte[] receiveBuffer = new byte[65535];
        while (!upstreamSocket.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket upstreamDatagram = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                upstreamSocket.receive(upstreamDatagram);

                if (!destinationHistory.acceptReply((InetSocketAddress) upstreamDatagram.getSocketAddress())) {
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);
                    continue;
                }

                byte[] receivedPayload = Arrays.copyOf(receiveBuffer, upstreamDatagram.getLength());
                if (replyWriter.send(new SocksEndpointAddress(upstreamDatagram.getAddress(), upstreamDatagram.getPort()), receivedPayload)) {
                    receivedByteCounter.addAndGet(receivedPayload.length);
                }
            } catch (PortUnreachableException unreachable) {
                trafficForwardingPolicy.failure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!upstreamSocket.isClosed()) {
                    handleRelayFailure.run();
                    trafficForwardingPolicy.failure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }
}
