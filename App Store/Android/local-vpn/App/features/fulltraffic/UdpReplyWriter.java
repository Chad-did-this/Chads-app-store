package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.concurrent.atomic.AtomicInteger;

public final class UdpReplyWriter {
    private final DatagramSocket clientRelaySocket;
    private final AtomicInteger clientPortNumber;
    private final TrafficForwardingPolicy trafficForwardingPolicy;

    public UdpReplyWriter(DatagramSocket clientRelaySocket, AtomicInteger clientPortNumber, TrafficForwardingPolicy trafficForwardingPolicy) {
        this.clientRelaySocket = clientRelaySocket;
        this.clientPortNumber = clientPortNumber;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
    }

    public boolean sendSocksUdpReply(SocksEndpointAddress sourceEndpoint, byte[] replyPayload) throws IOException {
        int destinationClientPort = clientPortNumber.get();
        if (destinationClientPort == 0 || clientRelaySocket.isClosed()) {
            return false;
        }
        if (!SocksUdpPacket.canEncodePayloadWithinUdpSizeLimit(sourceEndpoint, replyPayload.length)) {
            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_REPLY_TOO_LARGE);
            trafficForwardingPolicy.recordNetworkEvent("DROP", "UDP reply exceeds encapsulation limit");
            return false;
        }
        byte[] encodedSocksUdpReply = SocksUdpPacket.encodeSocksUdpFrame(sourceEndpoint, replyPayload);
        clientRelaySocket.send(new DatagramPacket(encodedSocksUdpReply, encodedSocksUdpReply.length, LocalSocksServer.LOOPBACK, destinationClientPort));
        return true;
    }
}
