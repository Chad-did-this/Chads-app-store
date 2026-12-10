package checks.dns;

import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import checks.support.TestExpectations;

public final class Ipv4DnsPacketChecks {
    private Ipv4DnsPacketChecks() {}

    public static void ipv4PacketRoundTrip() {
        byte[] query = DnsQueryFixture.example();
        byte[] packet = new byte[query.length + 28];
        packet[0] = 0x45;
        packet[9] = 17;
        packet[12] = 10;
        packet[15] = 1;
        packet[16] = 10;
        packet[17] = 77;
        packet[19] = 2;
        DnsQueryMessage.writeUnsigned16BitValue(packet, 2, packet.length);
        DnsQueryMessage.writeUnsigned16BitValue(packet, 20, 12345);
        DnsQueryMessage.writeUnsigned16BitValue(packet, 22, 53);
        DnsQueryMessage.writeUnsigned16BitValue(packet, 24, query.length + 8);
        System.arraycopy(query, 0, packet, 28, query.length);

        Ipv4DnsPacket parsed = Ipv4DnsPacket.parseIpv4UdpDnsQueryPacket(packet, packet.length);
        TestExpectations.require(parsed != null, "Virtual resolver packet parses");
        byte[] response = parsed.createIpv4UdpDnsResponsePacket(DnsQueryMessage.parseDnsQuery(query).createDnsFailureResponse(query, 3));
        TestExpectations.equal(53, DnsQueryMessage.readUnsigned16BitValue(response, 20), "Reply source port");
        TestExpectations.equal(12345, DnsQueryMessage.readUnsigned16BitValue(response, 22), "Reply client port");
        TestExpectations.require(response[12] == 10 && response[13] == 77, "Reply source address");
        TestExpectations.equal(response.length, DnsQueryMessage.readUnsigned16BitValue(response, 2), "Reply total length");
        packet[19] = 3;
        TestExpectations.require(Ipv4DnsPacket.parseIpv4UdpDnsQueryPacket(packet, packet.length) == null,
            "Other destination must not be intercepted by DNS Filter parser");
    }
}
