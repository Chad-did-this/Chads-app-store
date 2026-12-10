package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.concurrent.atomic.AtomicInteger;

public final class UdpReplyWriter {
    private final DatagramSocket relay;
    private final AtomicInteger clientPort;
    private final TrafficForwardingPolicy policy;

    public UdpReplyWriter(DatagramSocket relay, AtomicInteger clientPort, TrafficForwardingPolicy policy) {
        this.relay = relay;
        this.clientPort = clientPort;
        this.policy = policy;
    }

    public boolean send(SocksEndpointAddress source, byte[] payload) throws IOException {
        int port = clientPort.get();
        if (port == 0 || relay.isClosed()) {
            return false;
        }
        if (!SocksUdpPacket.fits(source, payload.length)) {
            policy.failure(NetworkFailureReason.UDP_REPLY_TOO_LARGE);
            policy.event("DROP", "UDP reply exceeds encapsulation limit");
            return false;
        }
        byte[] frame = SocksUdpPacket.encode(source, payload);
        relay.send(new DatagramPacket(frame, frame.length, LocalSocksServer.LOOPBACK, port));
        return true;
    }
}
