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
    public final byte[] payload;

    private Ipv4DnsPacket(byte[] originalRequestPacketBytes, int ipv4HeaderLength, byte[] payload) {
        this.originalRequestPacketBytes = originalRequestPacketBytes;
        this.ipv4HeaderLength = ipv4HeaderLength;
        this.payload = payload;
    }

    public static Ipv4DnsPacket parse(byte[] packet, int packetByteCount) {
        if (packet == null || packetByteCount < MIN_PACKET_BYTES || packetByteCount > packet.length
                || (packet[0] >>> 4 & 15) != 4 || (packet[9] & 255) != UDP_PROTOCOL) {
            return null;
        }

        int ipv4HeaderLength = (packet[0] & 15) * 4;
        int ipv4TotalPacketLength = readUnsigned16BitValue(packet, 2);

        if (ipv4HeaderLength < IPV4_HEADER_BYTES || ipv4HeaderLength + UDP_HEADER_BYTES > packetByteCount
                || ipv4TotalPacketLength > packetByteCount || (readUnsigned16BitValue(packet, 6) & 0x3fff) != 0) {
            return null;
        }

        if ((packet[16] & 255) != 10 || (packet[17] & 255) != 77
                || (packet[18] & 255) != 0 || (packet[19] & 255) != 2) {
            return null;
        }

        int udpDatagramLength = readUnsigned16BitValue(packet, ipv4HeaderLength + 4);

        if (readUnsigned16BitValue(packet, ipv4HeaderLength + 2) != DNS_PORT || udpDatagramLength < UDP_HEADER_BYTES
                || ipv4HeaderLength + udpDatagramLength != ipv4TotalPacketLength) {
            return null;
        }

        return new Ipv4DnsPacket(
            Arrays.copyOf(packet, ipv4TotalPacketLength),
            ipv4HeaderLength,
            Arrays.copyOfRange(packet, ipv4HeaderLength + UDP_HEADER_BYTES, ipv4HeaderLength + udpDatagramLength)
        );
    }

    public byte[] response(byte[] dnsResponsePayload) {
        byte[] packet = new byte[MIN_PACKET_BYTES + dnsResponsePayload.length];

        packet[0] = 0x45;
        packet[8] = 64;
        packet[9] = UDP_PROTOCOL;
        writeUnsigned16BitValue(packet, 2, packet.length);

        System.arraycopy(originalRequestPacketBytes, 16, packet, 12, 4);
        System.arraycopy(originalRequestPacketBytes, 12, packet, 16, 4);

        writeUnsigned16BitValue(packet, 20, DNS_PORT);
        writeUnsigned16BitValue(packet, 22, readUnsigned16BitValue(originalRequestPacketBytes, ipv4HeaderLength));
        writeUnsigned16BitValue(packet, 24, UDP_HEADER_BYTES + dnsResponsePayload.length);
        System.arraycopy(dnsResponsePayload, 0, packet, MIN_PACKET_BYTES, dnsResponsePayload.length);
        writeUnsigned16BitValue(packet, 10, calculateIpv4HeaderChecksum(packet, 0, IPV4_HEADER_BYTES));

        return packet;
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
