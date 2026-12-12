package checks.dns;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import checks.support.UdpEchoFixture;
import com.chads.localvpn.dns.DnsRequestScheduler;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.SocksUdpPacket;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

public final class DnsSchedulingChecks {

    private DnsSchedulingChecks() {}

    public static void overloadAndQueueAgeAreBounded() throws Exception {

        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch expired = new CountDownLatch(2);
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger unexpectedWork = new AtomicInteger();

        try (DnsRequestScheduler scheduler = new DnsRequestScheduler(1, 1, 100)) {
            scheduler.submitDnsRequest(budget -> {
                firstStarted.countDown();
                try {
                    releaseFirst.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }, unexpectedWork::incrementAndGet);

            try {
                TestExpectations.require(firstStarted.await(1, TimeUnit.SECONDS), "First DNS worker started");
                Runnable reject = () -> {
                    rejected.incrementAndGet();
                    expired.countDown();
                };
                scheduler.submitDnsRequest(budget -> unexpectedWork.incrementAndGet(), reject);
                scheduler.submitDnsRequest(budget -> unexpectedWork.incrementAndGet(), reject);
                TestExpectations.equal(1, rejected.get(), "Full bounded queue rejects immediately");
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(150));
                releaseFirst.countDown();
                TestExpectations.require(expired.await(1, TimeUnit.SECONDS), "Queued request expires from arrival time");
                TestExpectations.equal(0, unexpectedWork.get(), "Expired work never begins upstream networking");
                CountDownLatch healthy = new CountDownLatch(1);
                scheduler.submitDnsRequest(budget -> healthy.countDown(), unexpectedWork::incrementAndGet);
                TestExpectations.require(healthy.await(1, TimeUnit.SECONDS), "Valid work recovers after overload");
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    public static void slowDnsDoesNotBlockOrdinaryUdp() throws Exception {

        try (DnsServerFixture dns = new DnsServerFixture(query -> null, null);
             TrafficForwardingPolicy policy = new TrafficForwardingPolicy("", "",
                 new UpstreamDnsTransport(dns.endpoint(), new LoopbackProtection(), 2500), (kind, details) -> {});
             LocalSocksServer server = ProxyFixture.open(new LoopbackProtection(), policy);
             UdpEchoFixture echo = new UdpEchoFixture();
             SocksTestClient control = new SocksTestClient(server);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback())) {

            client.setSoTimeout(1000);
            TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP authentication");
            SocksEndpointAddress relay = control.request(3, client.getLocalPort(), 0);
            byte[] dnsFrame = SocksUdpPacket.encodeSocksUdpFrame(
                new SocksEndpointAddress(ProxyFixture.loopback(), 53), DnsQueryFixture.example());
            client.send(new DatagramPacket(dnsFrame, dnsFrame.length, relay.endpointIpAddress, relay.endpointPortNumber));
            dns.awaitUdp();

            byte[] ordinaryFrame = SocksUdpPacket.encodeSocksUdpFrame(
                new SocksEndpointAddress(ProxyFixture.loopback(), echo.port()), new byte[] {9, 8, 7});
            client.send(new DatagramPacket(ordinaryFrame, ordinaryFrame.length, relay.endpointIpAddress, relay.endpointPortNumber));
            DatagramPacket response = new DatagramPacket(new byte[128], 128);
            client.receive(response);
            TestExpectations.equalBytes(ordinaryFrame, Arrays.copyOf(response.getData(), response.getLength()),
                "Ordinary UDP completes while DNS is still waiting upstream");
            echo.awaitCompletion();
        }
    }
}
