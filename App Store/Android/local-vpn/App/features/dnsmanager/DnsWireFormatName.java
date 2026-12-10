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
    private static final int END_OF_DOMAIN_NAME = 0;
    private static final int UNKNOWN_ENCODED_NAME_END = -1;
    private static final int BITS_PER_BYTE = 8;
    private static final int INVALID_COMPRESSION_POINTER_TARGET = -1;
    private static final int DOMAIN_NAME_TERMINATOR_BYTES = 1;
    private static final int LABEL_LENGTH_FIELD_BYTES = 1;
    private static final int ASCII_LOWERCASE_OFFSET = 'a' - 'A';
    private static final int FIRST_PRINTABLE_NONSPACE_ASCII_BYTE = 33;
    private static final int LAST_PRINTABLE_ASCII_BYTE = 126;
    private static final int DECIMAL_RADIX = 10;
    private static final int DECIMAL_HUNDREDS_PLACE = 100;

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
        int encodedNameEndOffset = UNKNOWN_ENCODED_NAME_END;
        int decodedNameWireLength = DOMAIN_NAME_TERMINATOR_BYTES;

        StringBuilder decodedDomainName = new StringBuilder();
        ByteArrayOutputStream canonicalNameBytes = new ByteArrayOutputStream();

        for (int decodingStep = 0; decodingStep < MAXIMUM_DECODING_STEPS; decodingStep++) {

            if (!isValidNameByteOffset(dnsPacket, currentPacketByteOffset)) {
                return null;
            }

            int labelLengthOrPointer = dnsPacket[currentPacketByteOffset++] & UNSIGNED_BYTE_MASK;

            if (isCompressionPointer(labelLengthOrPointer)) {

                int compressionPointerTargetOffset = findValidCompressionPointerTarget(
                    dnsPacket, currentPacketByteOffset, labelLengthOrPointer);

                if (compressionPointerTargetOffset == INVALID_COMPRESSION_POINTER_TARGET) {
                    return null;
                }

                if (encodedNameEndOffset == UNKNOWN_ENCODED_NAME_END) {
                    encodedNameEndOffset = currentPacketByteOffset + 1;
                }

                currentPacketByteOffset = compressionPointerTargetOffset;
                continue;
            }

            if (!hasCompleteLabel(dnsPacket, currentPacketByteOffset, labelLengthOrPointer)) {
                return null;
            }

            if (labelLengthOrPointer == END_OF_DOMAIN_NAME) {

                return finishDecodedDomainName(decodedDomainName, canonicalNameBytes,
                    currentPacketByteOffset, encodedNameEndOffset);
            }

            decodedNameWireLength += labelLengthOrPointer + LABEL_LENGTH_FIELD_BYTES;

            if (decodedNameWireLength > MAXIMUM_ENCODED_NAME_BYTES) {
                return null;
            }

            appendDecodedLabel(dnsPacket, currentPacketByteOffset, labelLengthOrPointer,
                decodedDomainName, canonicalNameBytes);

            currentPacketByteOffset += labelLengthOrPointer;
        }

        return null;
    }

    private static int findValidCompressionPointerTarget(byte[] dnsPacket, int secondPointerByteOffset,
            int firstPointerByte) {

        if (secondPointerByteOffset >= dnsPacket.length) {
            return INVALID_COMPRESSION_POINTER_TARGET;
        }

        int pointerTargetOffset = readCompressionPointerTarget(dnsPacket, secondPointerByteOffset, firstPointerByte);

        if (pointerTargetOffset < DNS_HEADER_BYTES || pointerTargetOffset >= secondPointerByteOffset - 1) {
            return INVALID_COMPRESSION_POINTER_TARGET;
        }

        return pointerTargetOffset;
    }

    private static boolean hasCompleteLabel(byte[] dnsPacket, int labelStartOffset, int labelLength) {

        return labelLength <= MAXIMUM_LABEL_BYTES
            && labelStartOffset + labelLength <= dnsPacket.length;
    }

    private static DnsWireFormatName finishDecodedDomainName(StringBuilder decodedDomainName,
            ByteArrayOutputStream canonicalNameBytes, int currentPacketByteOffset, int encodedNameEndOffset) {

        canonicalNameBytes.write(END_OF_DOMAIN_NAME);

        String domainName = decodedDomainName.length() == 0 ? "." : decodedDomainName.toString();

        int finalEncodedNameEndOffset = encodedNameEndOffset == UNKNOWN_ENCODED_NAME_END ? currentPacketByteOffset : encodedNameEndOffset;

        return new DnsWireFormatName(domainName, finalEncodedNameEndOffset, canonicalNameBytes.toByteArray());
    }

    private static void appendDecodedLabel(byte[] dnsPacket, int labelStartOffset, int labelLength,
            StringBuilder decodedDomainName, ByteArrayOutputStream canonicalNameBytes) {

        if (decodedDomainName.length() > 0) {
            decodedDomainName.append('.');
        }

        canonicalNameBytes.write(labelLength);

        for (int labelByteIndex = 0; labelByteIndex < labelLength; labelByteIndex++) {

            int labelByte = dnsPacket[labelStartOffset + labelByteIndex] & UNSIGNED_BYTE_MASK;

            appendCanonicalLabelByte(canonicalNameBytes, labelByte);

            appendDisplayLabelByte(decodedDomainName, labelByte);
        }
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

        return ((firstPointerByte & COMPRESSION_POINTER_OFFSET_MASK) << BITS_PER_BYTE)
            | (dnsPacket[secondPointerByteOffset] & UNSIGNED_BYTE_MASK);
    }

    private static void appendCanonicalLabelByte(ByteArrayOutputStream canonicalNameBytes,
            int labelByte) {

        canonicalNameBytes.write(labelByte >= 'A' && labelByte <= 'Z' ? labelByte + ASCII_LOWERCASE_OFFSET : labelByte);
    }

    private static boolean isUnescapedDisplayLabelByte(int labelByte) {

        return labelByte >= FIRST_PRINTABLE_NONSPACE_ASCII_BYTE
            && labelByte <= LAST_PRINTABLE_ASCII_BYTE
            && labelByte != '.'
            && labelByte != '\\';
    }

    private static void appendDisplayLabelByte(StringBuilder decodedDomainName, int labelByte) {

        if (isUnescapedDisplayLabelByte(labelByte)) {

            decodedDomainName.append((char) labelByte);

        } else {

            decodedDomainName.append('\\')
                .append((char) ('0' + labelByte / DECIMAL_HUNDREDS_PLACE))
                .append((char) ('0' + labelByte / DECIMAL_RADIX % DECIMAL_RADIX))
                .append((char) ('0' + labelByte % DECIMAL_RADIX));
        }
    }
}
