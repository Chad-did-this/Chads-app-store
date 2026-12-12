package checks.udp;

import checks.policy.ForwardingOutcomeChecks;
import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnStatisticsSnapshot;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.SocksUdpPacket;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.net.DatagramPacket;
import java.net.DatagramSocket;

public final class UdpDiscardOutcomeChecks {

    private UdpDiscardOutcomeChecks() {}

    public static void rejectedDatagramsCountOnceAndValidTrafficContinues() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);

        try (TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "port:1", "127.0.0.1", new LoopbackProtection(),
                 ForwardingOutcomeChecks.measurements(token));
             LocalSocksServer proxy = ProxyFixture.open(new LoopbackProtection(), policy);
             SocksTestClient control = new SocksTestClient(proxy);
             DatagramSocket expected = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket attacker = new DatagramSocket(0, ProxyFixture.loopback());
             DatagramSocket destination = new DatagramSocket(0, ProxyFixture.loopback())) {

            expected.setSoTimeout(1500);
            destination.setSoTimeout(1500);
            TestExpectations.equal(0, control.authenticate(proxy.getProxyAuthenticationPassword()), "UDP source-check authentication");
            SocksEndpointAddress relay = control.request(3, expected.getLocalPort(), 0);
            byte[] valid = SocksUdpPacket.encodeSocksUdpFrame(
                new SocksEndpointAddress(ProxyFixture.loopback(), destination.getLocalPort()), new byte[] {9});

            for (int index = 0; index < 3; index++) {
                attacker.send(new DatagramPacket(valid, valid.length, relay.endpointIpAddress, relay.endpointPortNumber));
            }

            for (int index = 0; index < 2; index++) {
                expected.send(new DatagramPacket(new byte[] {0, 0, 1}, 3, relay.endpointIpAddress, relay.endpointPortNumber));
            }

            TestExpectations.counterEventually(5, VpnSessionStatistics.droppedPacketCount, "Rejected client and malformed frame drops recorded");
            expected.send(new DatagramPacket(valid, valid.length, relay.endpointIpAddress, relay.endpointPortNumber));
            DatagramPacket received = new DatagramPacket(new byte[32], 32);
            destination.receive(received);

            for (int index = 0; index < 2; index++) {
                attacker.send(new DatagramPacket(new byte[] {8}, 1, received.getSocketAddress()));
            }

            TestExpectations.counterEventually(7, VpnSessionStatistics.droppedPacketCount, "Untracked upstream replies recorded");
            destination.send(new DatagramPacket(new byte[] {9}, 1, received.getSocketAddress()));
            DatagramPacket reply = new DatagramPacket(new byte[64], 64);
            expected.receive(reply);
            TestExpectations.equalBytes(new byte[] {9}, SocksUdpPacket.decodeSocksUdpFrame(reply.getData(), reply.getLength()).udpPayloadBytes,
                "Valid traffic continues after both source rejection paths");
            byte[] blocked = SocksUdpPacket.encodeSocksUdpFrame(new SocksEndpointAddress(ProxyFixture.loopback(), 1), new byte[] {9});
            expected.send(new DatagramPacket(blocked, blocked.length, relay.endpointIpAddress, relay.endpointPortNumber));
            TestExpectations.counterEventually(8, VpnSessionStatistics.droppedPacketCount, "Actual policy-discarded packet recorded");
            VpnStatisticsSnapshot statistics = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(5, statistics.getOutcomeCount(NetworkOutcome.UNEXPECTED_UDP_SOURCE_DROPPED), "Rejected source paths each counted once");
            TestExpectations.equal(2, statistics.getOutcomeCount(NetworkOutcome.INVALID_UDP_PACKET_DROPPED), "Malformed frames classified");
            TestExpectations.equal(1, statistics.getOutcomeCount(NetworkOutcome.POLICY_PACKET_DROPPED), "Policy packet drop classified");
            TestExpectations.equal(1, statistics.getOutcomeCount(NetworkOutcome.PORT_RULE_BLOCKED), "Policy reason kept separately");
            TestExpectations.equal(1, statistics.blockedEvents, "One policy decision despite eight packet discards");
        } finally {
            token.cancel();
        }
    }
}
