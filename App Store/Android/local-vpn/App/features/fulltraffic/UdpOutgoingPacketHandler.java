package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.PortUnreachableException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpOutgoingPacketHandler implements Runnable {
    private final DatagramSocket relay;
    private final DatagramSocket upstream;
    private final AtomicInteger clientPort;
    private final UdpDestinationHistory history;
    private final TrafficForwardingPolicy policy;
    private final UdpReplyWriter replies;
    private final AtomicLong sent;
    private final Runnable failed;

    public UdpOutgoingPacketHandler(DatagramSocket relay, DatagramSocket upstream, AtomicInteger clientPort,
            UdpDestinationHistory history, TrafficForwardingPolicy policy, UdpReplyWriter replies,
            AtomicLong sent, Runnable failed) {
        this.relay = relay;
        this.upstream = upstream;
        this.clientPort = clientPort;
        this.history = history;
        this.policy = policy;
        this.replies = replies;
        this.sent = sent;
        this.failed = failed;
    }

    public void run() {
        byte[] buffer = new byte[65535];
        while (!relay.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                relay.receive(packet);
                if (!packet.getAddress().equals(LocalSocksServer.LOOPBACK)
                        || (clientPort.get() != 0 && packet.getPort() != clientPort.get())) {
                    policy.failure(NetworkFailureReason.UDP_UNEXPECTED_SOURCE);
                    continue;
                }
                SocksUdpPacket frame;
                try { frame = SocksUdpPacket.decode(buffer, packet.getLength()); }
                catch (IOException malformed) {
                    policy.failure(NetworkFailureReason.UDP_INVALID_FRAME);
                    continue;
                }
                SocksEndpointAddress target = frame.destination;
                if (!policy.allows(target)) continue;
                clientPort.compareAndSet(0, packet.getPort());
                if (target.port == 53) {
                    byte[] response;
                    try { response = policy.dns(frame.payload); }
                    catch (IOException invalidQuery) {
                        policy.failure(NetworkFailureReason.UDP_INVALID_FRAME);
                        continue;
                    }
                    replies.send(target, response);
                    continue;
                }
                InetSocketAddress endpoint = new InetSocketAddress(target.address, target.port);
                UdpDestinationHistory.Admission admitted = history.contact(endpoint);
                if (admitted == UdpDestinationHistory.Admission.FULL) {
                    policy.failure(NetworkFailureReason.UDP_DESTINATION_FULL);
                    policy.event("DROP", "UDP destination history full");
                    continue;
                }
                if (admitted == UdpDestinationHistory.Admission.NEW) policy.event("UDP", target.function toString() { [native code] }());
                upstream.send(new DatagramPacket(frame.payload, frame.payload.length, endpoint));
                sent.addAndGet(frame.payload.length);
            } catch (PortUnreachableException unreachable) {
                policy.failure(NetworkFailureReason.UDP_UPSTREAM_UNREACHABLE);
            } catch (IOException | RuntimeException socketFailure) {
                if (!relay.isClosed()) {
                    failed.run();
                    policy.failure(NetworkFailureReason.UDP_SOCKET_FAILED);
                }
                return;
            }
        }
    }
}
