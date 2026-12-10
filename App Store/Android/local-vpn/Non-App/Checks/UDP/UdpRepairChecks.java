package checks.udp;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.SocksEndpointAddress;
import com.chads.localvpn.forward.SocksUdpPacket;
import com.chads.localvpn.forward.UdpDestinationHistory;
import com.chads.localvpn.forward.UdpIncomingPacketHandler;
import com.chads.localvpn.forward.UdpReplyWriter;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class UdpRepairChecks {
    private UdpRepairChecks() {}

    public static void codecBoundsAndFragmentation() throws Exception {
        for (byte[] address : new byte[][] {{127,0,0,1}, {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1}}) {
            SocksEndpointAddress target = new SocksEndpointAddress(InetAddress.getByAddress(address), 12345);
            byte[] payload = new byte[SocksUdpPacket.MAXIMUM_SOCKS_UDP_FRAME_BYTES - 6 - address.length];
            payload[0] = 9; payload[payload.length - 1] = 7;
            byte[] frame = SocksUdpPacket.encodeSocksUdpFrame(target, payload);
            TestExpectations.equal(SocksUdpPacket.MAXIMUM_SOCKS_UDP_FRAME_BYTES, frame.length, "Largest encodable UDP frame");
            SocksUdpPacket decoded = SocksUdpPacket.decodeSocksUdpFrame(frame, frame.length);
            TestExpectations.require(decoded.destinationEndpoint.endpointIpAddress.equals(target.endpointIpAddress), "Address form preserved");
            TestExpectations.equal(target.endpointPortNumber, decoded.destinationEndpoint.endpointPortNumber, "Destination port preserved");
            TestExpectations.equalBytes(payload, decoded.udpPayloadBytes, "Boundary payload preserved");
            boolean oversized = false;
            try { SocksUdpPacket.encodeSocksUdpFrame(target, new byte[payload.length + 1]); }
            catch (IOException expected) { oversized = true; }
            TestExpectations.require(oversized, "Oversized encapsulated payload explicitly rejected");
            for (int index : new int[] {0, 2, 3}) {
                byte[] invalid = frame.clone(); invalid[index] = 3;
                boolean rejected = false;
                try { SocksUdpPacket.decodeSocksUdpFrame(invalid, invalid.length); } catch (IOException expected) { rejected = true; }
                TestExpectations.require(rejected, "Reserved, fragmented and unsupported address frames rejected");
            }
        }
        boolean invalidLength = false;
        try { SocksUdpPacket.decodeSocksUdpFrame(new byte[4], 20); } catch (IOException expected) { invalidLength = true; }
        TestExpectations.require(invalidLength, "Caller length cannot exceed received UDP buffer");
    }

    public static void inboundActivityRefreshesLifetime() throws Exception {
        AtomicLong clock = new AtomicLong();
        UdpDestinationHistory history = new UdpDestinationHistory(2, 100, clock::get);
        InetSocketAddress first = new InetSocketAddress(ProxyFixture.loopback(), 10001);
        InetSocketAddress second = new InetSocketAddress(ProxyFixture.loopback(), 10002);
        InetSocketAddress third = new InetSocketAddress(ProxyFixture.loopback(), 10003);
        TestExpectations.require(history.registerOutgoingUdpDestination(first) == UdpDestinationHistory.UdpDestinationAdmissionResult.NEW, "First destination admitted");
        history.registerOutgoingUdpDestination(second);
        TestExpectations.require(history.registerOutgoingUdpDestination(third) == UdpDestinationHistory.UdpDestinationAdmissionResult.FULL, "History capacity bounded");
        clock.set(90);
        TestExpectations.require(history.acceptReplyFromTrackedDestination(first), "Authorized incoming packet accepted");
        clock.set(180);
        TestExpectations.require(history.acceptReplyFromTrackedDestination(first), "Inbound activity survives outbound silence");
        TestExpectations.require(!history.acceptReplyFromTrackedDestination(second), "Unrefreshed endpoint expires");
        TestExpectations.require(!history.acceptReplyFromTrackedDestination(third), "Unsolicited endpoint remains rejected");
        TestExpectations.require(history.registerOutgoingUdpDestination(third) == UdpDestinationHistory.UdpDestinationAdmissionResult.NEW, "Expired slot reclaimed");
        clock.set(280);
        TestExpectations.require(!history.acceptReplyFromTrackedDestination(first), "Exact idle boundary expires");
    }

    public static void oversizedReplyNotCounted() throws Exception {
        InetSocketAddress expected = new InetSocketAddress(ProxyFixture.loopback(), 12345);
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger sends = new AtomicInteger();
        AtomicLong received = new AtomicLong();
        try (DatagramSocket upstream = new DatagramSocket((SocketAddress) null) {
                @Override public void receive(DatagramPacket packet) throws IOException {
                    if (reads.incrementAndGet() > 1) throw new SocketException("Controlled terminal error");
                    packet.setData(new byte[65507]); packet.setSocketAddress(expected);
                }
             };
             DatagramSocket relay = new DatagramSocket((SocketAddress) null) {
                @Override public void send(DatagramPacket packet) { sends.incrementAndGet(); }
             };
             TrafficForwardingPolicy policy = ProxyFixture.policy("", "")) {
            UdpDestinationHistory history = new UdpDestinationHistory();
            history.registerOutgoingUdpDestination(expected);
            UdpReplyWriter writer = new UdpReplyWriter(relay, new AtomicInteger(12346), policy);
            new UdpIncomingPacketHandler(upstream, history, policy, writer, received, upstream::close).run();
            TestExpectations.equal(0, sends.get(), "Unencodable reply not sent");
            TestExpectations.equal(0, received.get(), "Dropped payload not counted as successful reply");
        }
    }

    public static void fatalReadTerminatesWithoutSpin() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger stopped = new AtomicInteger();
        try (DatagramSocket upstream = new DatagramSocket((SocketAddress) null) {
                @Override public void receive(DatagramPacket packet) throws IOException {
                    reads.incrementAndGet(); throw new IOException("Controlled fatal receive failure");
                }
             };
             DatagramSocket relay = new DatagramSocket((SocketAddress) null);
             TrafficForwardingPolicy policy = ProxyFixture.policy("", "")) {
            UdpReplyWriter writer = new UdpReplyWriter(relay, new AtomicInteger(12345), policy);
            new UdpIncomingPacketHandler(upstream, new UdpDestinationHistory(), policy, writer,
                new AtomicLong(), stopped::incrementAndGet).run();
            TestExpectations.equal(1, reads.get(), "Fatal socket failure does not hot-loop");
            TestExpectations.equal(1, stopped.get(), "Association owner notified once");
        }
    }
}
