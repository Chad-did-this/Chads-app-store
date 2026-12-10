package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.PortUnreachableException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpIncomingPacketHandler implements Runnable {
    private final DatagramSocket upstream;
    private final UdpDestinationHistory history;
    private final TrafficForwardingPolicy policy;
    private final UdpReplyWriter replies;
    private final AtomicLong received;
    private final Runnable failed;

    public UdpIncomingPacketHandler(DatagramSocket upstream, UdpDestinationHistory history,
            TrafficForwardingPolicy policy, UdpReplyWriter replies, AtomicLong received, Runnable failed) {
        this.upstream = upstream;
        this.history = history;
        this.policy = policy;
        this.replies = replies;
        this.received = received;
        this.failed = failed;
    }

    public void run() {
        byte[] buffer = new byte[65535];
        while (!upstream.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                upstream.receive(packet);
                if (!history.acceptReply((InetSocketAddress) packet.getSocketAddress())) {
                    policy.failure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);
                    continue;
                }
                byte[] payload = Arrays.copyOf(buffer, packet.getLength());
                if (replies.send(new SocksEndpointAddress(packet.getAddress(), packet.getPort()), payload)) {
                    received.addAndGet(payload.length);
                }
            } catch (PortUnreachableException unreachable) {
                policy.failure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!upstream.isClosed()) {
                    failed.run();
                    policy.failure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }
}
