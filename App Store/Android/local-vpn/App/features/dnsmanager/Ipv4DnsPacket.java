package com.chads.localvpn.dns;

import java.util.Arrays;
import static com.chads.localvpn.dns.DnsQueryMessage.writeUnsigned16BitValue;
import static com.chads.localvpn.dns.DnsQueryMessage.readUnsigned16BitValue;

public final class Ipv4DnsPacket {

    private static final int IPV4_HEADER_BYTES = 20;
    private static final int UDP_HEADER_BYTES = 8;
    private static final int MIN_PACKET_BYTES = IPV4_HEADER_BYTES + UDP_HEADER_BYTES;
    private static final int UDP_PROTOCOL = 17;
    private static final int DNS_PORT = 53;

    private final byte[] originalRequestPacketBytes;
    private final int ipv4HeaderLength;
    public final byte[] dnsQueryPayload;

    private Ipv4DnsPacket(byte[] originalRequestPacketBytes, int ipv4HeaderLength, byte[] dnsQueryPayload) {
        this.originalRequestPacketBytes = originalRequestPacketBytes;
        this.ipv4HeaderLength = ipv4HeaderLength;
        this.dnsQueryPayload = dnsQueryPayload;
    }

    public static Ipv4DnsPacket parseIpv4UdpDnsQueryPacket(byte[] incomingIpv4PacketBytes, int packetByteCount) {
        if (incomingIpv4PacketBytes == null || packetByteCount < MIN_PACKET_BYTES || packetByteCount > incomingIpv4PacketBytes.length
                || (incomingIpv4PacketBytes[0] >>> 4 & 15) != 4 || (incomingIpv4PacketBytes[9] & 255) != UDP_PROTOCOL) {
            return null;
        }

        int ipv4HeaderLength = (incomingIpv4PacketBytes[0] & 15) * 4;
        int ipv4TotalPacketLength = readUnsigned16BitValue(incomingIpv4PacketBytes, 2);

        if (ipv4HeaderLength < IPV4_HEADER_BYTES || ipv4HeaderLength + UDP_HEADER_BYTES > packetByteCount
                || ipv4TotalPacketLength > packetByteCount || (readUnsigned16BitValue(incomingIpv4PacketBytes, 6) & 0x3fff) != 0) {
            return null;
        }

        if ((incomingIpv4PacketBytes[16] & 255) != 10 || (incomingIpv4PacketBytes[17] & 255) != 77
                || (incomingIpv4PacketBytes[18] & 255) != 0 || (incomingIpv4PacketBytes[19] & 255) != 2) {
            return null;
        }

        int udpDatagramLength = readUnsigned16BitValue(incomingIpv4PacketBytes, ipv4HeaderLength + 4);

        if (readUnsigned16BitValue(incomingIpv4PacketBytes, ipv4HeaderLength + 2) != DNS_PORT || udpDatagramLength < UDP_HEADER_BYTES
                || ipv4HeaderLength + udpDatagramLength != ipv4TotalPacketLength) {
            return null;
        }

        return new Ipv4DnsPacket(
            Arrays.copyOf(incomingIpv4PacketBytes, ipv4TotalPacketLength),
            ipv4HeaderLength,
            Arrays.copyOfRange(incomingIpv4PacketBytes, ipv4HeaderLength + UDP_HEADER_BYTES, ipv4HeaderLength + udpDatagramLength)
        );
    }

    public byte[] createIpv4UdpDnsResponsePacket(byte[] dnsResponsePayload) {
        byte[] outgoingIpv4ResponseBytes = new byte[MIN_PACKET_BYTES + dnsResponsePayload.length];

        outgoingIpv4ResponseBytes[0] = 0x45;
        outgoingIpv4ResponseBytes[8] = 64;
        outgoingIpv4ResponseBytes[9] = UDP_PROTOCOL;
        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, 2, outgoingIpv4ResponseBytes.length);

        System.arraycopy(originalRequestPacketBytes, 16, outgoingIpv4ResponseBytes, 12, 4);
        System.arraycopy(originalRequestPacketBytes, 12, outgoingIpv4ResponseBytes, 16, 4);

        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, 20, DNS_PORT);
        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, 22, readUnsigned16BitValue(originalRequestPacketBytes, ipv4HeaderLength));
        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, 24, UDP_HEADER_BYTES + dnsResponsePayload.length);
        System.arraycopy(dnsResponsePayload, 0, outgoingIpv4ResponseBytes, MIN_PACKET_BYTES, dnsResponsePayload.length);
        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, 10, calculateIpv4HeaderChecksum(outgoingIpv4ResponseBytes, 0, IPV4_HEADER_BYTES));

        return outgoingIpv4ResponseBytes;
    }

    private static int calculateIpv4HeaderChecksum(byte[] packetBytes, int checksumStartOffset, int packetByteCount) {
        long checksumSum = 0;

        for (int checksumByteOffset = checksumStartOffset; checksumByteOffset < checksumStartOffset + packetByteCount; checksumByteOffset += 2) {
            checksumSum += readUnsigned16BitValue(packetBytes, checksumByteOffset);
        }

        while ((checksumSum >>> 16) != 0) {
            checksumSum = (checksumSum & 65535) + (checksumSum >>> 16);
        }

        return (int) (~checksumSum) & 65535;
    }
}
