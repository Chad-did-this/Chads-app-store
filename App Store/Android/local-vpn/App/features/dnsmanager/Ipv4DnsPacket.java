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

    private final byte[] request;
    private final int headerLength;
    public final byte[] payload;

    private Ipv4DnsPacket(byte[] request, int headerLength, byte[] payload) {
        this.request = request;
        this.headerLength = headerLength;
        this.payload = payload;
    }

    public static Ipv4DnsPacket parse(byte[] packet, int length) {
        if (packet == null || length < MIN_PACKET_BYTES || length > packet.length
                || (packet[0] >>> 4 & 15) != 4 || (packet[9] & 255) != UDP_PROTOCOL) {
            return null;
        }

        int headerLength = (packet[0] & 15) * 4;
        int totalLength = readUnsigned16BitValue(packet, 2);

        if (headerLength < IPV4_HEADER_BYTES || headerLength + UDP_HEADER_BYTES > length
                || totalLength > length || (readUnsigned16BitValue(packet, 6) & 0x3fff) != 0) {
            return null;
        }

        if ((packet[16] & 255) != 10 || (packet[17] & 255) != 77
                || (packet[18] & 255) != 0 || (packet[19] & 255) != 2) {
            return null;
        }

        int udpLength = readUnsigned16BitValue(packet, headerLength + 4);

        if (readUnsigned16BitValue(packet, headerLength + 2) != DNS_PORT || udpLength < UDP_HEADER_BYTES
                || headerLength + udpLength != totalLength) {
            return null;
        }

        return new Ipv4DnsPacket(
            Arrays.copyOf(packet, totalLength),
            headerLength,
            Arrays.copyOfRange(packet, headerLength + UDP_HEADER_BYTES, headerLength + udpLength)
        );
    }

    public byte[] response(byte[] dns) {
        byte[] packet = new byte[MIN_PACKET_BYTES + dns.length];

        packet[0] = 0x45;
        packet[8] = 64;
        packet[9] = UDP_PROTOCOL;
        writeUnsigned16BitValue(packet, 2, packet.length);

        System.arraycopy(request, 16, packet, 12, 4);
        System.arraycopy(request, 12, packet, 16, 4);

        writeUnsigned16BitValue(packet, 20, DNS_PORT);
        writeUnsigned16BitValue(packet, 22, readUnsigned16BitValue(request, headerLength));
        writeUnsigned16BitValue(packet, 24, UDP_HEADER_BYTES + dns.length);
        System.arraycopy(dns, 0, packet, MIN_PACKET_BYTES, dns.length);
        writeUnsigned16BitValue(packet, 10, checksum(packet, 0, IPV4_HEADER_BYTES));

        return packet;
    }

    private static int checksum(byte[] data, int start, int length) {
        long sum = 0;

        for (int index = start; index < start + length; index += 2) {
            sum += readUnsigned16BitValue(data, index);
        }

        while ((sum >>> 16) != 0) {
            sum = (sum & 65535) + (sum >>> 16);
        }

        return (int) (~sum) & 65535;
    }
}
