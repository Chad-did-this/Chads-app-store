package com.chads.localvpn.dns;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

public final class DnsWireFormatName {

    private static final int DNS_HEADER_BYTES = 12;
    private static final int UNSIGNED_BYTE_MASK = 255;
    private static final int COMPRESSION_POINTER_FLAG_MASK = 192;
    private static final int COMPRESSION_POINTER_OFFSET_MASK = 63;
    private static final int MAXIMUM_LABEL_BYTES = 63;
    private static final int MAXIMUM_ENCODED_NAME_BYTES = 255;
    private static final int MAXIMUM_DECODING_STEPS = 256;

    public final String decodedDomainName;
    public final int encodedDomainNameEndOffset;
    private final byte[] canonicalNameBytes;

    private DnsWireFormatName(String displayName, int encodedNameEndOffset,
            byte[] canonicalNameBytes) {

        this.decodedDomainName = displayName;
        this.encodedDomainNameEndOffset = encodedNameEndOffset;
        this.canonicalNameBytes = canonicalNameBytes;
    }

    public boolean hasSameCanonicalDomainName(DnsWireFormatName otherDomainName) {

        return Arrays.equals(canonicalNameBytes, otherDomainName.canonicalNameBytes);
    }

    public static DnsWireFormatName readDomainNameFromPacket(byte[] dnsPacket, int nameStartOffset) {

        if (dnsPacket == null) {
            return null;
        }

        int currentPacketByteOffset = nameStartOffset;
        int encodedNameEndOffset = -1;
        int decodedNameWireLength = 1;

        StringBuilder decodedDomainName = new StringBuilder();
        ByteArrayOutputStream canonicalNameBytes = new ByteArrayOutputStream();

        for (int decodingStep = 0; decodingStep < MAXIMUM_DECODING_STEPS; decodingStep++) {

            if (!isValidNameByteOffset(dnsPacket, currentPacketByteOffset)) {
                return null;
            }

            int labelLengthOrPointer = dnsPacket[currentPacketByteOffset++] & UNSIGNED_BYTE_MASK;

            if (isCompressionPointer(labelLengthOrPointer)) {

                if (currentPacketByteOffset >= dnsPacket.length) {
                    return null;
                }

                int compressionPointerTargetOffset =
                    readCompressionPointerTarget(dnsPacket, currentPacketByteOffset, labelLengthOrPointer);

                if (compressionPointerTargetOffset < DNS_HEADER_BYTES
                        || compressionPointerTargetOffset >= currentPacketByteOffset - 1) {
                    return null;
                }

                if (encodedNameEndOffset < 0) {
                    encodedNameEndOffset = currentPacketByteOffset + 1;
                }

                currentPacketByteOffset = compressionPointerTargetOffset;
                continue;
            }

            if (labelLengthOrPointer > MAXIMUM_LABEL_BYTES
                    || currentPacketByteOffset + labelLengthOrPointer > dnsPacket.length) {
                return null;
            }

            if (labelLengthOrPointer == 0) {

                canonicalNameBytes.write(0);

                return new DnsWireFormatName(
                    decodedDomainName.length() == 0 ? "." : decodedDomainName.toString(),
                    encodedNameEndOffset < 0 ? currentPacketByteOffset : encodedNameEndOffset,
                    canonicalNameBytes.toByteArray()
                );
            }

            decodedNameWireLength += labelLengthOrPointer + 1;

            if (decodedNameWireLength > MAXIMUM_ENCODED_NAME_BYTES) {
                return null;
            }

            if (decodedDomainName.length() > 0) {
                decodedDomainName.append('.');
            }

            canonicalNameBytes.write(labelLengthOrPointer);

            for (int labelByteIndex = 0; labelByteIndex < labelLengthOrPointer; labelByteIndex++) {

                int labelByte = dnsPacket[currentPacketByteOffset++] & UNSIGNED_BYTE_MASK;

                appendCanonicalLabelByte(canonicalNameBytes, labelByte);

                appendDisplayLabelByte(decodedDomainName, labelByte);
            }
        }

        return null;
    }

    private static boolean isValidNameByteOffset(byte[] dnsPacket, int packetByteOffset) {

        return packetByteOffset >= DNS_HEADER_BYTES && packetByteOffset < dnsPacket.length;
    }

    private static boolean isCompressionPointer(int labelLengthOrPointer) {

        return (labelLengthOrPointer & COMPRESSION_POINTER_FLAG_MASK)
            == COMPRESSION_POINTER_FLAG_MASK;
    }

    private static int readCompressionPointerTarget(byte[] dnsPacket,
            int secondPointerByteOffset, int firstPointerByte) {

        return ((firstPointerByte & COMPRESSION_POINTER_OFFSET_MASK) << 8)
            | (dnsPacket[secondPointerByteOffset] & UNSIGNED_BYTE_MASK);
    }

    private static void appendCanonicalLabelByte(ByteArrayOutputStream canonicalNameBytes,
            int labelByte) {

        canonicalNameBytes.write(labelByte >= 'A' && labelByte <= 'Z' ? labelByte + 32 : labelByte);
    }

    private static void appendDisplayLabelByte(StringBuilder decodedDomainName, int labelByte) {

        if (labelByte >= 33 && labelByte <= 126 && labelByte != '.' && labelByte != '\\') {

            decodedDomainName.append((char) labelByte);

        } else {

            decodedDomainName.append('\\')
                .append((char) ('0' + labelByte / 100))
                .append((char) ('0' + labelByte / 10 % 10))
                .append((char) ('0' + labelByte % 10));
        }
    }
}
