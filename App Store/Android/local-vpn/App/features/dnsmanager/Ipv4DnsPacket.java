package com.chads.localvpn.dns;

import java.util.Arrays;
import static com.chads.localvpn.dns.DnsQueryMessage.writeUnsigned16BitValue;
import static com.chads.localvpn.dns.DnsQueryMessage.readUnsigned16BitValue;

public final class Ipv4DnsPacket {

    private static final int IPV4_HEADER_BYTES = 20;
    private static final int UDP_HEADER_BYTES = 8;
    private static final int MINIMUM_IPV4_UDP_PACKET_BYTES = IPV4_HEADER_BYTES + UDP_HEADER_BYTES;
    private static final int UDP_PROTOCOL_NUMBER = 17;
    private static final int DNS_DESTINATION_PORT = 53;

    private static final int CHECKSUM_WORD_BITS = 16;
    private static final int CHECKSUM_WORD_BYTES = 2;
    private static final int CHECKSUM_WORD_MASK = 65535;
    private static final int IPV4_VERSION_AND_LENGTH_OFFSET = 0;

    private static final int IPV4_VERSION = 4;
    private static final int IPV4_VERSION_SHIFT = 4;
    private static final int IPV4_HEADER_WORD_MASK = 15;
    private static final int IPV4_HEADER_WORD_BYTES = 4;
    private static final int UNSIGNED_BYTE_MASK = 255;
    private static final int IPV4_TOTAL_LENGTH_OFFSET = 2;
    private static final int IPV4_FRAGMENT_FIELD_OFFSET = 6;
    private static final int IPV4_FRAGMENT_MASK = 0x3fff;
    private static final int IPV4_TTL_OFFSET = 8;
    private static final int IPV4_PROTOCOL_OFFSET = 9;
    private static final int IPV4_CHECKSUM_OFFSET = 10;
    private static final int IPV4_SOURCE_ADDRESS_OFFSET = 12;
    private static final int IPV4_DESTINATION_ADDRESS_OFFSET = 16;
    private static final int IPV4_ADDRESS_BYTES = 4;
    private static final int UDP_DESTINATION_PORT_OFFSET = 2;
    private static final int UDP_LENGTH_OFFSET = 4;
    private static final int DEFAULT_RESPONSE_TTL = 64;
    private static final byte IPV4_VERSION_AND_HEADER_LENGTH = 0x45;
    private static final byte[] VIRTUAL_DNS_ADDRESS = {10, 77, 0, 2};

    private final byte[] originalRequestPacketBytes;
    private final int ipv4HeaderLength;
    public final byte[] dnsQueryPayload;

    private Ipv4DnsPacket(byte[] originalRequestPacketBytes, int ipv4HeaderLength, byte[] dnsQueryPayload) {
        this.originalRequestPacketBytes = originalRequestPacketBytes;
        this.ipv4HeaderLength = ipv4HeaderLength;
        this.dnsQueryPayload = dnsQueryPayload;
    }

    public static Ipv4DnsPacket parseIpv4UdpDnsQueryPacket(byte[] incomingIpv4PacketBytes, int packetByteCount) {

        if (!hasValidPacketSize(incomingIpv4PacketBytes, packetByteCount)) {
            return null;
        }

        if (!isIpv4UdpPacket(incomingIpv4PacketBytes)) {
            return null;
        }

        int ipv4HeaderLength = readIpv4HeaderLength(incomingIpv4PacketBytes);
        int ipv4TotalPacketLength = readUnsigned16BitValue(incomingIpv4PacketBytes, IPV4_TOTAL_LENGTH_OFFSET);

        if (!hasValidIpv4HeaderAndLength(ipv4HeaderLength, ipv4TotalPacketLength, packetByteCount)) {
            return null;
        }

        if (isFragmentedIpv4Packet(incomingIpv4PacketBytes)) {
            return null;
        }

        if (!isAddressedToVirtualDnsServer(incomingIpv4PacketBytes)) {
            return null;
        }

        int udpDatagramLength = readUnsigned16BitValue(incomingIpv4PacketBytes, ipv4HeaderLength + UDP_LENGTH_OFFSET);

        if (!hasValidDnsDatagram(incomingIpv4PacketBytes, ipv4HeaderLength, ipv4TotalPacketLength, udpDatagramLength)) {
            return null;
        }

        return new Ipv4DnsPacket(
            Arrays.copyOf(incomingIpv4PacketBytes, ipv4TotalPacketLength),
            ipv4HeaderLength,
            Arrays.copyOfRange(incomingIpv4PacketBytes, ipv4HeaderLength + UDP_HEADER_BYTES,
                ipv4HeaderLength + udpDatagramLength));
    }

    private static boolean hasValidPacketSize(byte[] packetBytes, int packetByteCount) {

        return packetBytes != null
            && packetByteCount >= MINIMUM_IPV4_UDP_PACKET_BYTES
            && packetByteCount <= packetBytes.length;
    }

    private static boolean isIpv4UdpPacket(byte[] packetBytes) {

        return (packetBytes[IPV4_VERSION_AND_LENGTH_OFFSET] >>> IPV4_VERSION_SHIFT & IPV4_HEADER_WORD_MASK) == IPV4_VERSION
            && (packetBytes[IPV4_PROTOCOL_OFFSET] & UNSIGNED_BYTE_MASK) == UDP_PROTOCOL_NUMBER;
    }

    private static int readIpv4HeaderLength(byte[] packetBytes) {

        return (packetBytes[IPV4_VERSION_AND_LENGTH_OFFSET] & IPV4_HEADER_WORD_MASK) * IPV4_HEADER_WORD_BYTES;
    }

    private static boolean hasValidIpv4HeaderAndLength(int headerLength, int totalLength, int packetByteCount) {

        return headerLength >= IPV4_HEADER_BYTES
            && headerLength + UDP_HEADER_BYTES <= packetByteCount
            && totalLength <= packetByteCount;
    }

    private static boolean isFragmentedIpv4Packet(byte[] packetBytes) {

        return (readUnsigned16BitValue(packetBytes, IPV4_FRAGMENT_FIELD_OFFSET) & IPV4_FRAGMENT_MASK) != 0;
    }

    private static boolean isAddressedToVirtualDnsServer(byte[] packetBytes) {

        for (int addressByteIndex = 0; addressByteIndex < IPV4_ADDRESS_BYTES; addressByteIndex++) {

            if (packetBytes[IPV4_DESTINATION_ADDRESS_OFFSET + addressByteIndex] != VIRTUAL_DNS_ADDRESS[addressByteIndex]) {
                return false;
            }
        }

        return true;
    }

    private static boolean hasValidDnsDatagram(byte[] packetBytes, int headerLength, int totalLength, int datagramLength) {

        return readUnsigned16BitValue(packetBytes, headerLength + UDP_DESTINATION_PORT_OFFSET) == DNS_DESTINATION_PORT
            && datagramLength >= UDP_HEADER_BYTES
            && headerLength + datagramLength == totalLength;
    }

    public byte[] createIpv4UdpDnsResponsePacket(byte[] dnsResponsePayload) {

        byte[] outgoingIpv4ResponseBytes = new byte[MINIMUM_IPV4_UDP_PACKET_BYTES + dnsResponsePayload.length];

        writeIpv4ResponseHeader(outgoingIpv4ResponseBytes);

        writeUdpResponseHeader(outgoingIpv4ResponseBytes, dnsResponsePayload.length);

        System.arraycopy(dnsResponsePayload, 0, outgoingIpv4ResponseBytes, MINIMUM_IPV4_UDP_PACKET_BYTES, dnsResponsePayload.length);

        writeUnsigned16BitValue(outgoingIpv4ResponseBytes, IPV4_CHECKSUM_OFFSET,
            calculateIpv4HeaderChecksum(outgoingIpv4ResponseBytes, 0, IPV4_HEADER_BYTES));

        return outgoingIpv4ResponseBytes;
    }

    private void writeIpv4ResponseHeader(byte[] responseBytes) {

        responseBytes[IPV4_VERSION_AND_LENGTH_OFFSET] = IPV4_VERSION_AND_HEADER_LENGTH;
        responseBytes[IPV4_TTL_OFFSET] = DEFAULT_RESPONSE_TTL;
        responseBytes[IPV4_PROTOCOL_OFFSET] = UDP_PROTOCOL_NUMBER;

        writeUnsigned16BitValue(responseBytes, IPV4_TOTAL_LENGTH_OFFSET, responseBytes.length);

        System.arraycopy(originalRequestPacketBytes, IPV4_DESTINATION_ADDRESS_OFFSET,
            responseBytes, IPV4_SOURCE_ADDRESS_OFFSET, IPV4_ADDRESS_BYTES);

        System.arraycopy(originalRequestPacketBytes, IPV4_SOURCE_ADDRESS_OFFSET,
            responseBytes, IPV4_DESTINATION_ADDRESS_OFFSET, IPV4_ADDRESS_BYTES);
    }

    private void writeUdpResponseHeader(byte[] responseBytes, int dnsPayloadLength) {

        writeUnsigned16BitValue(responseBytes, IPV4_HEADER_BYTES, DNS_DESTINATION_PORT);

        writeUnsigned16BitValue(responseBytes, IPV4_HEADER_BYTES + UDP_DESTINATION_PORT_OFFSET,
            readUnsigned16BitValue(originalRequestPacketBytes, ipv4HeaderLength));

        writeUnsigned16BitValue(responseBytes, IPV4_HEADER_BYTES + UDP_LENGTH_OFFSET,
            UDP_HEADER_BYTES + dnsPayloadLength);
    }

    private static int calculateIpv4HeaderChecksum(byte[] packetBytes, int checksumStartOffset, int packetByteCount) {
        long checksumSum = 0;

        int checksumEndOffset = checksumStartOffset + packetByteCount;

        for (int checksumByteOffset = checksumStartOffset;
                checksumByteOffset < checksumEndOffset;
                checksumByteOffset += CHECKSUM_WORD_BYTES) {

            checksumSum += readUnsigned16BitValue(packetBytes, checksumByteOffset);
        }

        while (hasChecksumCarryBits(checksumSum)) {

            checksumSum = foldCarryBitsIntoChecksum(checksumSum);
        }

        return invertChecksumWord(checksumSum);
    }

    private static boolean hasChecksumCarryBits(long checksumSum) {

        return (checksumSum >>> CHECKSUM_WORD_BITS) != 0;
    }

    private static long foldCarryBitsIntoChecksum(long checksumSum) {

        return (checksumSum & CHECKSUM_WORD_MASK) + (checksumSum >>> CHECKSUM_WORD_BITS);
    }

    private static int invertChecksumWord(long checksumSum) {

        return (int) (~checksumSum) & CHECKSUM_WORD_MASK;
    }
}
