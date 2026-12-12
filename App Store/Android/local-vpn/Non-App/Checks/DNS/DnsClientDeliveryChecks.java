package checks.dns;

import checks.policy.ForwardingOutcomeChecks;
import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.data.DnsPayloadDirection;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class DnsClientDeliveryChecks {

    private DnsClientDeliveryChecks() {}

    public static void udpAndTcpRepliesCountAfterSuccessfulWrites() throws Exception {

        VpnSessionCancellationToken token = new VpnSessionCancellationToken();
        VpnSessionStatistics.resetStatisticsForNewSession(token);
        CountDownLatch written = new CountDownLatch(2);

        try (TrafficForwardingPolicy policy = new TrafficForwardingPolicy("example.com", "", "127.0.0.1",
                 new LoopbackProtection(), ForwardingOutcomeChecks.measurements(token, written::countDown));
             LocalSocksServer proxy = ProxyFixture.open(new LoopbackProtection(), policy);
             SocksTestClient udpControl = new SocksTestClient(proxy);
             SocksTestClient tcp = new SocksTestClient(proxy);
             DatagramSocket udpClient = new DatagramSocket(0, ProxyFixture.loopback())) {

            udpClient.setSoTimeout(1500);
            TestExpectations.equal(0, udpControl.authenticate(proxy.getProxyAuthenticationPassword()), "UDP authentication");
            SocksEndpointAddress relay = udpControl.request(3, udpClient.getLocalPort(), 0);
            byte[] query = DnsQueryFixture.example();
            byte[] request = SocksUdpPacket.encodeSocksUdpFrame(new SocksEndpointAddress(ProxyFixture.loopback(), 53), query);
            udpClient.send(new DatagramPacket(request, request.length, relay.endpointIpAddress, relay.endpointPortNumber));
            DatagramPacket udpReply = new DatagramPacket(new byte[2048], 2048);
            udpClient.receive(udpReply);
            byte[] udpPayload = SocksUdpPacket.decodeSocksUdpFrame(udpReply.getData(), udpReply.getLength()).udpPayloadBytes;
            TestExpectations.equal(3, udpPayload[3] & 15, "UDP local denial reply received");
            TestExpectations.equal(0, tcp.authenticate(proxy.getProxyAuthenticationPassword()), "TCP authentication");
            tcp.request(1, 53, 0);
            tcp.output().writeShort(query.length);
            tcp.output().write(query);
            tcp.output().flush();
            int tcpLength = tcp.input().readUnsignedShort();
            byte[] tcpPayload = new byte[tcpLength];
            tcp.input().readFully(tcpPayload);
            TestExpectations.equalBytes(udpPayload, tcpPayload, "TCP and UDP carry the same local DNS reply");
            TestExpectations.require(written.await(1, TimeUnit.SECONDS), "Both successful write callbacks completed");
            VpnStatisticsSnapshot statistics = VpnSessionStatistics.getStatisticsSnapshot();
            TestExpectations.equal(2, statistics.getOutcomeCount(NetworkOutcome.DNS_REPLY_WRITTEN), "One outcome per successful client reply");
            TestExpectations.equal(udpPayload.length + tcpPayload.length,
                statistics.getDnsPayloadBytes(DnsPayloadDirection.CLIENT_REPLY_WRITTEN), "Payload bytes exclude SOCKS and TCP framing");
            TestExpectations.equal(udpPayload.length + tcpPayload.length,
                statistics.getDnsPayloadBytes(DnsPayloadDirection.LOCAL_REPLY_GENERATED), "Generated and written local replies are distinct counters");
            TestExpectations.equal(0, statistics.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY), "Local denial adds no internet query bytes");
            TestExpectations.equal(2, statistics.blockedEvents, "Two domain decisions, no double count from reply writes");
            TestExpectations.equal(0, statistics.networkErrors, "Successful local replies do not report transport errors");
        } finally {
            token.cancel();
        }
    }
}
