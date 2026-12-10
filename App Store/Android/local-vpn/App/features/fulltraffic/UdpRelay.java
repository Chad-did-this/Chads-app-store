package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpRelay {
    private final SocketProtection protection;
    private final TrafficForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent;
    private final AtomicLong received;
    private final SessionResourceRegistry sockets;

    public UdpRelay(SocketProtection protection, TrafficForwardingPolicy policy, ExecutorService workers,
            AtomicLong sent, AtomicLong received, SessionResourceRegistry sockets) {
        this.protection = protection;
        this.policy = policy;
        this.workers = workers;
        this.sent = sent;
        this.received = received;
        this.sockets = sockets;
    }

    public void run(Socket control, DataOutputStream response, int requestedPort) throws IOException {
        try (SessionResourceRegistry.Lease<DatagramSocket> local = sockets.track(new DatagramSocket(0, LocalSocksServer.LOOPBACK));
             SessionResourceRegistry.Lease<DatagramSocket> remote = sockets.track(new DatagramSocket(null))) {
            DatagramSocket relay = local.get();
            DatagramSocket upstream = remote.get();
            if (!protection.protect(upstream)) {
                policy.failure(NetworkFailureReason.PROTECT_FAILED);
                LocalSocksServer.reply(response, 1, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, 0));
                return;
            }
            upstream.bind(new InetSocketAddress(0));
            AtomicInteger clientPort = new AtomicInteger(requestedPort);
            UdpDestinationHistory history = new UdpDestinationHistory();
            UdpReplyWriter replies = new UdpReplyWriter(relay, clientPort, policy);
            Runnable failed = () -> {
                relay.close();
                upstream.close();
                try { control.close(); }
                catch (IOException closeFailure) { policy.failure(NetworkFailureReason.CONNECTION_IO_FAILED); }
            };
            LocalSocksServer.reply(response, 0, new SocksEndpointAddress(LocalSocksServer.LOOPBACK, relay.getLocalPort()));
            Future<?> outgoing = null;
            Future<?> incoming = null;
            try {
                outgoing = workers.submit(new UdpOutgoingPacketHandler(relay, upstream, clientPort,
                    history, policy, replies, sent, failed));
                incoming = workers.submit(new UdpIncomingPacketHandler(upstream, history, policy, replies, received, failed));
                while (control.getInputStream().read() != -1) {}
            } finally {
                relay.close();
                upstream.close();
                if (outgoing != null) outgoing.cancel(true);
                if (incoming != null) incoming.cancel(true);
            }
        }
    }
}
