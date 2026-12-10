package com.chads.localvpn.dns;

import java.util.Arrays;

public final class DnsQueryMessage {

    private static final int DNS_HEADER_BYTES = 12;
    private static final int MINIMUM_QUERY_BYTES = 17;
    private static final int MAXIMUM_DNS_MESSAGE_BYTES = 65535;
    private static final int QUESTION_METADATA_BYTES = 4;
    private static final int QUESTION_COUNT_OFFSET = 4;

    public final String requestedDomainName;
    public final int questionEndByteOffset;
    public final int requestedRecordType;
    public final int requestedRecordClass;
    final DnsWireFormatName questionName;

    private DnsQueryMessage(DnsWireFormatName decodedQuestionName, int queryRecordType,
            int queryRecordClass) {

        requestedDomainName = decodedQuestionName.decodedDomainName;
        questionName = decodedQuestionName;
        questionEndByteOffset = decodedQuestionName.encodedDomainNameEndOffset + QUESTION_METADATA_BYTES;
        requestedRecordType = queryRecordType;
        requestedRecordClass = queryRecordClass;
    }

    public static DnsQueryMessage parseDnsQuery(byte[] dnsQueryBytes) {

        if (!hasValidQueryHeader(dnsQueryBytes)) {
            return null;
        }

        DnsWireFormatName decodedQuestionName =
            DnsWireFormatName.readDomainNameFromPacket(dnsQueryBytes, DNS_HEADER_BYTES);

        if (decodedQuestionName == null
                || decodedQuestionName.encodedDomainNameEndOffset + QUESTION_METADATA_BYTES > dnsQueryBytes.length) {
            return null;
        }

        int queryRecordType = readUnsigned16BitValue(dnsQueryBytes, decodedQuestionName.encodedDomainNameEndOffset);
        int queryRecordClass = readUnsigned16BitValue(dnsQueryBytes, decodedQuestionName.encodedDomainNameEndOffset + 2);

        return new DnsQueryMessage(decodedQuestionName, queryRecordType, queryRecordClass);
    }

    private static boolean hasValidQueryHeader(byte[] dnsQueryBytes) {

        return dnsQueryBytes != null
            && dnsQueryBytes.length >= MINIMUM_QUERY_BYTES
            && dnsQueryBytes.length <= MAXIMUM_DNS_MESSAGE_BYTES
            && (dnsQueryBytes[2] & 0xf8) == 0
            && readUnsigned16BitValue(dnsQueryBytes, QUESTION_COUNT_OFFSET) == 1;
    }

    public byte[] createDnsFailureResponse(byte[] originalQueryBytes, int responseCode) {

        byte[] failureResponse = Arrays.copyOf(originalQueryBytes, questionEndByteOffset);

        failureResponse[2] = (byte) (0x80 | (originalQueryBytes[2] & 1));
        failureResponse[3] = (byte) (0x80 | responseCode);

        Arrays.fill(failureResponse, 6, DNS_HEADER_BYTES, (byte) 0);

        return failureResponse;
    }

    public static int readUnsigned16BitValue(byte[] packetBytes, int byteOffset) {

        return ((packetBytes[byteOffset] & 255) << 8) | (packetBytes[byteOffset + 1] & 255);
    }

    public static void writeUnsigned16BitValue(byte[] packetBytes, int byteOffset, int unsignedValue) {

        packetBytes[byteOffset] = (byte) (unsignedValue >>> 8);
        packetBytes[byteOffset + 1] = (byte) unsignedValue;
    }
}
