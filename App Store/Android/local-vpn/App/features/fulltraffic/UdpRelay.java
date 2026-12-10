package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.OwnedResources;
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
    private final ForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent;
    private final AtomicLong received;
    private final OwnedResources sockets;

    public UdpRelay(SocketProtection protection, ForwardingPolicy policy, ExecutorService workers,
            AtomicLong sent, AtomicLong received, OwnedResources sockets) {
        this.protection = protection;
        this.policy = policy;
        this.workers = workers;
        this.sent = sent;
        this.received = received;
        this.sockets = sockets;
    }

    public void run(Socket control, DataOutputStream response, int requestedPort) throws IOException {
        try (OwnedResources.Lease<DatagramSocket> local = sockets.track(new DatagramSocket(0, LocalSocksServer.LOOPBACK));
             OwnedResources.Lease<DatagramSocket> remote = sockets.track(new DatagramSocket(null))) {
            DatagramSocket relay = local.get();
            DatagramSocket upstream = remote.get();
            if (!protection.protect(upstream)) {
                policy.failure(FailureReason.PROTECT_FAILED);
                LocalSocksServer.reply(response, 1, new SocksAddress(LocalSocksServer.LOOPBACK, 0));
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
                catch (IOException closeFailure) { policy.failure(FailureReason.CONNECTION_IO_FAILED); }
            };
            LocalSocksServer.reply(response, 0, new SocksAddress(LocalSocksServer.LOOPBACK, relay.getLocalPort()));
            Future<?> outgoing = null;
            Future<?> incoming = null;
            try {
                outgoing = workers.submit(new UdpOutgoingPackets(relay, upstream, clientPort,
                    history, policy, replies, sent, failed));
                incoming = workers.submit(new UdpIncomingPackets(upstream, history, policy, replies, received, failed));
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
