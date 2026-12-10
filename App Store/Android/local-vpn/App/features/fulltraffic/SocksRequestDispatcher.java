package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.OwnedResources;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.data.NetworkLimits;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;

final class SocksRequestDispatcher {

    private final SocketProtection protection;
    private final ForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent;
    private final AtomicLong received;
    private final OwnedResources upstreams;
    private final int tcpIdleMillis;

    SocksRequestDispatcher(SocketProtection protection, ForwardingPolicy policy,
            ExecutorService workers, AtomicLong sent, AtomicLong received,
            OwnedResources upstreams, int tcpIdleMillis) {
        this.protection = protection;
        this.policy = policy;
        this.workers = workers;
        this.sent = sent;
        this.received = received;
        this.upstreams = upstreams;
        this.tcpIdleMillis = tcpIdleMillis;
    }

    void dispatch(Socket client, DataInputStream input, DataOutputStream output,
            SocksRequest request) throws IOException {
        SocksAddress target = request.target;

        if (request.command == 1) {
            if (!policy.allows(target)) {
                LocalSocksServer.reply(output, 2, new SocksAddress(LocalSocksServer.LOOPBACK, 0));
                return;
            }

            if (target.port == 53) {
                client.setSoTimeout(NetworkLimits.DNS_TCP_IDLE_TIMEOUT_MS);
                LocalSocksServer.reply(output, 0, new SocksAddress(LocalSocksServer.LOOPBACK, 0));
                DnsTcpSession.run(input, output, policy);
            } else {
                new TcpRelay(protection, policy, workers, sent, received, upstreams, tcpIdleMillis)
                    .run(client, target, output);
            }
        } else if (request.command == 3) {
            client.setSoTimeout(0);
            new UdpRelay(protection, policy, workers, sent, received, upstreams)
                .run(client, output, target.port);
        } else {
            LocalSocksServer.reply(output, 7, new SocksAddress(LocalSocksServer.LOOPBACK, 0));
        }
    }
}
