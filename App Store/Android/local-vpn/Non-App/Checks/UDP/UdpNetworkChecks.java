package checks.udp;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import checks.support.UdpEchoFixture;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.SocksUdpPacket;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class UdpNetworkChecks {
    private UdpNetworkChecks() {}

    private static byte[] receive(DatagramSocket socket) throws Exception {
        socket.setSoTimeout(2000);
        DatagramPacket packet = new DatagramPacket(new byte[1024], 1024);
        socket.receive(packet);
        return Arrays.copyOf(packet.getData(), packet.getLength());
    }

    public static void rejectsBadClientAndContinues() throws Exception {
        CountDownLatch wrongSource = new CountDownLatch(1);
        CountDownLatch malformed = new CountDownLatch(1);
        TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "", "127.0.0.1", new LoopbackProtection(), (kind, detail) -> {
            if (kind.equals("ERROR UDP_UNEXPECTED_SOURCE")) wrongSource.countDown();
            if (kind.equals("ERROR UDP_INVALID_FRAME")) malformed.countDown();
        });
        try (LocalSocksServer server = new LocalSocksServer(new LoopbackProtection(), policy);
             UdpEchoFixture echo = new UdpEchoFixture();
             SocksTestClient control = new SocksTestClient(server);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket rogue = new DatagramSocket(0, ProxyFixture.loopback())) {
            TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP source authentication");
            SocksEndpointAddress relay = control.request(3, client.getLocalPort(), 0);
            byte[] valid = SocksUdpPacket.encodeSocksUdpFrame(new SocksEndpointAddress(ProxyFixture.loopback(), echo.port()), new byte[] {9,8,7});
            rogue.send(new DatagramPacket(valid, valid.length, relay.endpointIpAddress, relay.endpointPortNumber));
            TestExpectations.require(wrongSource.await(2, TimeUnit.SECONDS), "Wrong client source explicitly rejected");
            byte[] fragment = valid.clone(); fragment[2] = 1;
            client.send(new DatagramPacket(fragment, fragment.length, relay.endpointIpAddress, relay.endpointPortNumber));
            TestExpectations.require(malformed.await(2, TimeUnit.SECONDS), "Unsupported fragment rejected");
            client.send(new DatagramPacket(valid, valid.length, relay.endpointIpAddress, relay.endpointPortNumber));
            TestExpectations.equalBytes(valid, receive(client), "Malformed traffic does not kill valid association");
            echo.awaitCompletion();
            TestExpectations.counterEventually(3, server.forwardedSentByteCount, "Rejected frames do not count as sent");
            TestExpectations.counterEventually(3, server.forwardedReceivedByteCount, "Only delivered payload counted");
        }
    }

    public static void rejectsUnexpectedUpstream() throws Exception {
        CountDownLatch rejected = new CountDownLatch(1);
        TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "", "127.0.0.1", new LoopbackProtection(), (kind, detail) -> {
            if (kind.equals("ERROR UDP_UNEXPECTED_SOURCE")) rejected.countDown();
        });
        try (LocalSocksServer server = new LocalSocksServer(new LoopbackProtection(), policy);
             DatagramSocket target = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket rogue = new DatagramSocket(0, ProxyFixture.loopback());
             SocksTestClient control = new SocksTestClient(server);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback())) {
            target.setSoTimeout(2000);
            CompletableFuture<Void> completion = new CompletableFuture<>();
            Thread peer = new Thread(() -> {
                try {
                    DatagramPacket request = new DatagramPacket(new byte[128], 128);
                    target.receive(request);
                    rogue.send(new DatagramPacket(new byte[] {0}, 1, request.getSocketAddress()));
                    TestExpectations.require(rejected.await(2, TimeUnit.SECONDS), "Unexpected upstream source rejected");
                    target.send(request);
                    completion.complete(null);
                } catch (Exception | AssertionError error) { completion.completeExceptionally(error); }
            }, "test-udp-source-validation");
            peer.setDaemon(true); peer.start();
            try {
                TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP upstream authentication");
                SocksEndpointAddress relay = control.request(3, client.getLocalPort(), 0);
                byte[] frame = SocksUdpPacket.encodeSocksUdpFrame(new SocksEndpointAddress(ProxyFixture.loopback(), target.getLocalPort()), new byte[] {4,5,6});
                client.send(new DatagramPacket(frame, frame.length, relay.endpointIpAddress, relay.endpointPortNumber));
                TestExpectations.equalBytes(frame, receive(client), "Unexpected peer cannot inject a client reply");
                completion.get(2, TimeUnit.SECONDS);
            } finally {
                target.close(); peer.interrupt(); peer.join(2500);
                TestExpectations.require(!peer.isAlive(), "UDP peer fixture reclaimed");
            }
        }
    }

    public static void protectionFailureRepliesAndCloses() throws Exception {
        AtomicReference<DatagramSocket> upstream = new AtomicReference<>();
        CountDownLatch diagnosed = new CountDownLatch(1);
        SocketProtection protection = new SocketProtection() {
            public boolean protectSocketFromVpnRouting(Socket socket) { return false; }
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) { upstream.set(socket); return false; }
        };
        TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "", "127.0.0.1", protection, (kind, detail) -> {
            if (kind.equals("ERROR PROTECT_FAILED")) diagnosed.countDown();
        });
        try (LocalSocksServer server = new LocalSocksServer(protection, policy);
             SocksTestClient control = new SocksTestClient(server)) {
            TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP protection authentication");
            control.request(3, 0, 1);
            TestExpectations.require(diagnosed.await(2, TimeUnit.SECONDS), "Protection failure diagnosed");
            server.close();
            TestExpectations.require(upstream.get().isClosed(), "Rejected UDP acquisition releases socket");
        }
    }

    public static void stopClosesAssociationSockets() throws Exception {
        AtomicReference<DatagramSocket> upstream = new AtomicReference<>();
        SocketProtection protection = new SocketProtection() {
            public boolean protectSocketFromVpnRouting(Socket socket) { return true; }
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) { upstream.set(socket); return true; }
        };
        try (LocalSocksServer server = new LocalSocksServer(protection, ProxyFixture.policy("", ""));
             SocksTestClient control = new SocksTestClient(server)) {
            TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP cancellation authentication");
            SocksEndpointAddress relay = control.request(3, 0, 0);
            server.cancelProxyConnections();
            TestExpectations.require(upstream.get().isClosed(), "Session stop closes protected UDP socket");
            server.close();
            boolean closed;
            try { closed = control.input().read() == -1; } catch (SocketException expected) { closed = true; }
            TestExpectations.require(closed, "Stopped association closes TCP control");
            try (DatagramSocket replacement = new DatagramSocket(null)) {
                replacement.bind(new InetSocketAddress(relay.endpointIpAddress, relay.endpointPortNumber));
                TestExpectations.equal(relay.endpointPortNumber, replacement.getLocalPort(), "Local UDP relay port released");
            }
        }
    }
}
