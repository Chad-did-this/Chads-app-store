package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.PortUnreachableException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpIncomingPackets implements Runnable {
    private final DatagramSocket upstream;
    private final UdpDestinationHistory history;
    private final ForwardingPolicy policy;
    private final UdpReplyWriter replies;
    private final AtomicLong received;
    private final Runnable failed;

    public UdpIncomingPackets(DatagramSocket upstream, UdpDestinationHistory history,
            ForwardingPolicy policy, UdpReplyWriter replies, AtomicLong received, Runnable failed) {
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
                    policy.failure(FailureReason.UDP_UNEXPECTED_SOURCE);
                    continue;
                }
                byte[] payload = Arrays.copyOf(buffer, packet.getLength());
                if (replies.send(new SocksAddress(packet.getAddress(), packet.getPort()), payload)) {
                    received.addAndGet(payload.length);
                }
            } catch (PortUnreachableException unreachable) {
                policy.failure(FailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!upstream.isClosed()) {
                    failed.run();
                    policy.failure(FailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }
}
