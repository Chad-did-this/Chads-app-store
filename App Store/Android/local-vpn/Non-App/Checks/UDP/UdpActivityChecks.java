package checks.udp;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.SocksUdpPacket;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public final class UdpActivityChecks {

    private static final int IDLE_BUDGET_MS = 240;

    private UdpActivityChecks() {}

    private static LocalSocksServer proxy() throws Exception {

        return ProxyFixture.open(new LoopbackProtection(), ProxyFixture.policy("", ""), 2000, IDLE_BUDGET_MS, 1000);
    }

    private static SocksEndpointAddress associate(LocalSocksServer proxy, SocksTestClient control, int clientPort) throws Exception {

        TestExpectations.equal(0, control.authenticate(proxy.getProxyAuthenticationPassword()), "UDP client authenticated");
        return control.request(3, clientPort, 0);
    }

    private static void send(DatagramSocket client, SocksEndpointAddress relay, SocksEndpointAddress target, byte value) throws Exception {

        byte[] frame = SocksUdpPacket.encodeSocksUdpFrame(target, new byte[] {value});
        client.send(new DatagramPacket(frame, frame.length, relay.endpointIpAddress, relay.endpointPortNumber));
    }

    public static void idleAssociationClosesAndCapacityRecovers() throws Exception {

        try (LocalSocksServer proxy = proxy(); SocksTestClient control = new SocksTestClient(proxy)) {
            associate(proxy, control, 0);
            TestExpectations.equal(-1, control.input().read(), "Idle UDP control connection closes");

            try (SocksTestClient replacement = new SocksTestClient(proxy)) {
                associate(proxy, replacement, 0);
                TestExpectations.require(proxy.isProxyHealthy(), "Idle cleanup leaves proxy able to accept new traffic");
            }
        }
    }

    public static void successfulOutgoingTrafficRefreshesDeadline() throws Exception {

        try (LocalSocksServer proxy = proxy(); SocksTestClient control = new SocksTestClient(proxy);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket target = new DatagramSocket(0, ProxyFixture.loopback())) {

            target.setSoTimeout(1500);
            SocksEndpointAddress relay = associate(proxy, control, client.getLocalPort());
            SocksEndpointAddress destination = new SocksEndpointAddress(ProxyFixture.loopback(), target.getLocalPort());

            for (int index = 0; index < 10; index++) {
                send(client, relay, destination, (byte) index);
                DatagramPacket request = new DatagramPacket(new byte[16], 16);
                target.receive(request);
                TestExpectations.equal(index, request.getData()[0], "Outgoing packet survives beyond initial idle budget");
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(60));
            }

            TestExpectations.equal(-1, control.input().read(), "Association expires after valid outgoing traffic stops");
            TestExpectations.equal(10, proxy.forwardedSentByteCount.get(), "Only forwarded payload counted");
        }
    }

    public static void successfulIncomingTrafficRefreshesDeadline() throws Exception {

        try (LocalSocksServer proxy = proxy(); SocksTestClient control = new SocksTestClient(proxy);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket target = new DatagramSocket(0, ProxyFixture.loopback())) {

            target.setSoTimeout(1500);
            client.setSoTimeout(1500);
            SocksEndpointAddress relay = associate(proxy, control, client.getLocalPort());
            SocksEndpointAddress destination = new SocksEndpointAddress(ProxyFixture.loopback(), target.getLocalPort());
            send(client, relay, destination, (byte) 7);
            DatagramPacket original = new DatagramPacket(new byte[16], 16);
            target.receive(original);

            for (int index = 0; index < 10; index++) {
                target.send(new DatagramPacket(new byte[] {(byte) index}, 1, original.getSocketAddress()));
                DatagramPacket reply = new DatagramPacket(new byte[64], 64);
                client.receive(reply);
                byte[] payload = SocksUdpPacket.decodeSocksUdpFrame(reply.getData(), reply.getLength()).udpPayloadBytes;
                TestExpectations.equal(index, payload[0], "Incoming reply refreshes association activity");
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(60));
            }

            TestExpectations.equal(-1, control.input().read(), "Association expires after valid incoming traffic stops");
            TestExpectations.equal(10, proxy.forwardedReceivedByteCount.get(), "Only delivered reply payload counted");
        }
    }

    public static void wrongClientCannotKeepAssociationAlive() throws Exception {

        try (LocalSocksServer proxy = proxy(); SocksTestClient control = new SocksTestClient(proxy);
             DatagramSocket expectedClient = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket wrongClient = new DatagramSocket(0, ProxyFixture.loopback())) {

            SocksEndpointAddress relay = associate(proxy, control, expectedClient.getLocalPort());
            SocksEndpointAddress destination = new SocksEndpointAddress(ProxyFixture.loopback(), 12345);

            for (int index = 0; index < 12; index++) {
                send(wrongClient, relay, destination, (byte) index);
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(40));
            }

            TestExpectations.equal(-1, control.input().read(), "Rejected source traffic cannot refresh idle deadline");
            TestExpectations.equal(0, proxy.forwardedSentByteCount.get(), "Wrong-client packets never forwarded");
        }
    }

    public static void controlJunkCannotKeepAssociationAlive() throws Exception {

        try (LocalSocksServer proxy = proxy(); SocksTestClient control = new SocksTestClient(proxy)) {
            associate(proxy, control, 0);

            for (int index = 0; index < 12; index++) {
                try {
                    control.output().write(9);
                    control.output().flush();
                } catch (IOException closedAtIdleDeadline) {
                    break;
                }

                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(40));
            }

            TestExpectations.equal(-1, control.input().read(), "Control bytes cannot masquerade as forwarded UDP traffic");
        }
    }
}
