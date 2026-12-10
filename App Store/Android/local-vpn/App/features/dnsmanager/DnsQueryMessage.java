package com.chads.localvpn.dns;

import java.util.Arrays;

public final class DnsQueryMessage {

    private static final int DNS_HEADER_BYTES = 12;
    private static final int MINIMUM_QUERY_BYTES = 17;
    private static final int MAXIMUM_DNS_MESSAGE_BYTES = 65535;
    private static final int QUESTION_METADATA_BYTES = 4;
    private static final int QUESTION_COUNT_OFFSET = 4;
    private static final int QUESTION_CLASS_RELATIVE_OFFSET = 2;
    private static final int FIRST_FLAGS_BYTE_OFFSET = 2;
    private static final int SECOND_FLAGS_BYTE_OFFSET = 3;
    private static final int RESPONSE_AND_OPCODE_MASK = 0xf8;
    private static final int RESPONSE_FLAG = 0x80;
    private static final int RECURSION_DESIRED_FLAG = 1;
    private static final int RECURSION_AVAILABLE_FLAG = 0x80;
    private static final int ANSWER_COUNT_OFFSET = 6;
    private static final int UNSIGNED_BYTE_MASK = 255;
    private static final int BITS_PER_BYTE = 8;
    private static final int EXPECTED_QUESTION_COUNT = 1;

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

        if (!hasCompleteQuestionMetadata(decodedQuestionName, dnsQueryBytes)) {
            return null;
        }

        int queryRecordType = readUnsigned16BitValue(dnsQueryBytes, decodedQuestionName.encodedDomainNameEndOffset);
        int queryRecordClass = readUnsigned16BitValue(dnsQueryBytes, decodedQuestionName.encodedDomainNameEndOffset + QUESTION_CLASS_RELATIVE_OFFSET);

        return new DnsQueryMessage(decodedQuestionName, queryRecordType, queryRecordClass);
    }

    private static boolean hasValidQueryHeader(byte[] dnsQueryBytes) {

        return dnsQueryBytes != null
            && dnsQueryBytes.length >= MINIMUM_QUERY_BYTES
            && dnsQueryBytes.length <= MAXIMUM_DNS_MESSAGE_BYTES
            && hasStandardQueryFlags(dnsQueryBytes)
            && readUnsigned16BitValue(dnsQueryBytes, QUESTION_COUNT_OFFSET) == EXPECTED_QUESTION_COUNT;
    }

    private static boolean hasStandardQueryFlags(byte[] dnsQueryBytes) {

        return (dnsQueryBytes[FIRST_FLAGS_BYTE_OFFSET] & RESPONSE_AND_OPCODE_MASK) == 0;
    }

    private static boolean hasCompleteQuestionMetadata(DnsWireFormatName decodedQuestionName, byte[] dnsQueryBytes) {

        return decodedQuestionName != null
            && decodedQuestionName.encodedDomainNameEndOffset + QUESTION_METADATA_BYTES <= dnsQueryBytes.length;
    }

    public byte[] createDnsFailureResponse(byte[] originalQueryBytes, int responseCode) {

        byte[] failureResponse = Arrays.copyOf(originalQueryBytes, questionEndByteOffset);

        writeFailureResponseFlags(failureResponse, originalQueryBytes, responseCode);

        clearResponseRecordCounts(failureResponse);

        return failureResponse;
    }

    private void writeFailureResponseFlags(byte[] failureResponse, byte[] originalQueryBytes, int responseCode) {

        failureResponse[FIRST_FLAGS_BYTE_OFFSET] = (byte) (RESPONSE_FLAG
            | (originalQueryBytes[FIRST_FLAGS_BYTE_OFFSET] & RECURSION_DESIRED_FLAG));

        failureResponse[SECOND_FLAGS_BYTE_OFFSET] = (byte) (RECURSION_AVAILABLE_FLAG | responseCode);
    }

    private void clearResponseRecordCounts(byte[] failureResponse) {

        Arrays.fill(failureResponse, ANSWER_COUNT_OFFSET, DNS_HEADER_BYTES, (byte) 0);
    }

    public static int readUnsigned16BitValue(byte[] packetBytes, int byteOffset) {

        return ((packetBytes[byteOffset] & UNSIGNED_BYTE_MASK) << BITS_PER_BYTE) | (packetBytes[byteOffset + 1] & UNSIGNED_BYTE_MASK);
    }

    public static void writeUnsigned16BitValue(byte[] packetBytes, int byteOffset, int unsignedValue) {

        packetBytes[byteOffset] = (byte) (unsignedValue >>> BITS_PER_BYTE);
        packetBytes[byteOffset + 1] = (byte) unsignedValue;
    }
}
