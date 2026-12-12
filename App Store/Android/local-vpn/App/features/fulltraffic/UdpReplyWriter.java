package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkOutcome;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.concurrent.atomic.AtomicInteger;

public final class UdpReplyWriter {

    private static final int CLIENT_UDP_PORT_NOT_SELECTED = 0;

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
        if (destinationClientPort == CLIENT_UDP_PORT_NOT_SELECTED || clientRelaySocket.isClosed()) {
            return false;
        }
        if (!canSendReplyWithinFrameSizeLimit(sourceEndpoint, replyPayload)) {
            return false;
        }
        byte[] encodedSocksUdpReply = SocksUdpPacket.encodeSocksUdpFrame(sourceEndpoint, replyPayload);
        clientRelaySocket.send(new DatagramPacket(encodedSocksUdpReply, encodedSocksUdpReply.length,
            LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, destinationClientPort));
        return true;
    }

    private boolean canSendReplyWithinFrameSizeLimit(SocksEndpointAddress sourceEndpoint, byte[] replyPayload) {

        if (SocksUdpPacket.canEncodePayloadWithinUdpSizeLimit(sourceEndpoint, replyPayload.length)) {
            return true;
        }

        trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_REPLY_TOO_LARGE);
        trafficForwardingPolicy.recordNetworkOutcome(NetworkOutcome.PACKET_DROPPED);
        trafficForwardingPolicy.recordNetworkEvent("DROP", "UDP reply exceeds encapsulation limit");

        return false;
    }
}
