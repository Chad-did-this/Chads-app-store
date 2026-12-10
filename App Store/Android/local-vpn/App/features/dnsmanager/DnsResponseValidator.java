package com.chads.localvpn.dns;

import java.io.IOException;

public final class DnsResponseValidator {

    private static final int DNS_HEADER_BYTES = 12;
    private static final int MINIMUM_DNS_MESSAGE_BYTES = 17;
    private static final int MAXIMUM_DNS_MESSAGE_BYTES = 65535;
    private static final int FLAGS_BYTE_OFFSET = 2;
    private static final int RESPONSE_FLAG = 128;
    private static final int OPCODE_MASK = 120;
    private static final int TRUNCATED_RESPONSE_FLAG = 2;
    private static final int TRANSACTION_ID_OFFSET = 0;
    private static final int QUESTION_COUNT_OFFSET = 4;
    private static final int ANSWER_COUNT_OFFSET = 6;
    private static final int AUTHORITY_COUNT_OFFSET = 8;
    private static final int ADDITIONAL_COUNT_OFFSET = 10;
    private static final int QUESTION_METADATA_BYTES = 4;
    private static final int RECORD_HEADER_BYTES = 10;
    private static final int RECORD_CLASS_OFFSET = 2;
    private static final int RECORD_DATA_LENGTH_OFFSET = 8;
    private static final int INTERNET_RECORD_CLASS = 1;
    private static final int IPV4_ADDRESS_RECORD = 1;
    private static final int IPV6_ADDRESS_RECORD = 28;
    private static final int NAME_SERVER_RECORD = 2;
    private static final int CANONICAL_NAME_RECORD = 5;
    private static final int POINTER_RECORD = 12;
    private static final int IPV4_ADDRESS_RECORD_BYTES = 4;
    private static final int IPV6_ADDRESS_RECORD_BYTES = 16;
    private static final int EXPECTED_QUESTION_COUNT = 1;

    private DnsResponseValidator() {}

    public static int validateResponseQuestion(byte[] dnsQueryBytes, byte[] dnsResponseBytes)
            throws IOException {

        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(dnsQueryBytes);

        validateResponseHeader(parsedDnsQuery, dnsQueryBytes, dnsResponseBytes);

        DnsWireFormatName responseQuestionName =
            DnsWireFormatName.readDomainNameFromPacket(dnsResponseBytes, DNS_HEADER_BYTES);

        validateMatchingQuestion(parsedDnsQuery, responseQuestionName, dnsResponseBytes);

        return responseQuestionName.encodedDomainNameEndOffset + QUESTION_METADATA_BYTES;
    }

    private static void validateResponseHeader(DnsQueryMessage parsedDnsQuery,
            byte[] dnsQueryBytes, byte[] dnsResponseBytes) throws IOException {

        if (parsedDnsQuery == null || !hasValidResponseSize(dnsResponseBytes)) {
            throw new IOException("DNS response header mismatch");
        }

        if (!hasMatchingResponseHeader(dnsQueryBytes, dnsResponseBytes)) {
            throw new IOException("DNS response header mismatch");
        }
    }

    private static boolean hasValidResponseSize(byte[] dnsResponseBytes) {

        return dnsResponseBytes != null
            && dnsResponseBytes.length >= MINIMUM_DNS_MESSAGE_BYTES
            && dnsResponseBytes.length <= MAXIMUM_DNS_MESSAGE_BYTES;
    }

    private static boolean hasMatchingResponseHeader(byte[] dnsQueryBytes, byte[] dnsResponseBytes) {

        return hasResponseFlag(dnsResponseBytes)
            && hasMatchingOperationCode(dnsQueryBytes, dnsResponseBytes)
            && hasMatchingTransactionId(dnsQueryBytes, dnsResponseBytes)
            && hasExpectedQuestionCount(dnsResponseBytes);
    }

    private static boolean hasResponseFlag(byte[] dnsResponseBytes) {

        return (dnsResponseBytes[FLAGS_BYTE_OFFSET] & RESPONSE_FLAG) != 0;
    }

    private static boolean hasMatchingOperationCode(byte[] dnsQueryBytes, byte[] dnsResponseBytes) {

        return (dnsResponseBytes[FLAGS_BYTE_OFFSET] & OPCODE_MASK)
            == (dnsQueryBytes[FLAGS_BYTE_OFFSET] & OPCODE_MASK);
    }

    private static boolean hasMatchingTransactionId(byte[] dnsQueryBytes, byte[] dnsResponseBytes) {

        return DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, TRANSACTION_ID_OFFSET)
            == DnsQueryMessage.readUnsigned16BitValue(dnsQueryBytes, TRANSACTION_ID_OFFSET);
    }

    private static boolean hasExpectedQuestionCount(byte[] dnsResponseBytes) {

        return DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, QUESTION_COUNT_OFFSET)
            == EXPECTED_QUESTION_COUNT;
    }

    private static void validateMatchingQuestion(DnsQueryMessage parsedDnsQuery,
            DnsWireFormatName responseQuestionName, byte[] dnsResponseBytes) throws IOException {

        if (!hasCompleteResponseQuestion(responseQuestionName, dnsResponseBytes)
                || !parsedDnsQuery.questionName.hasSameCanonicalDomainName(responseQuestionName)
                || !hasMatchingQuestionRecordType(parsedDnsQuery, responseQuestionName, dnsResponseBytes)
                || !hasMatchingQuestionRecordClass(parsedDnsQuery, responseQuestionName, dnsResponseBytes)) {

            throw new IOException("DNS response question mismatch");
        }
    }

    private static boolean hasCompleteResponseQuestion(DnsWireFormatName responseQuestionName,
            byte[] dnsResponseBytes) {

        return responseQuestionName != null
            && responseQuestionName.encodedDomainNameEndOffset + QUESTION_METADATA_BYTES
                <= dnsResponseBytes.length;
    }

    private static boolean hasMatchingQuestionRecordType(DnsQueryMessage parsedDnsQuery,
            DnsWireFormatName responseQuestionName, byte[] dnsResponseBytes) {

        return DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes,
            responseQuestionName.encodedDomainNameEndOffset) == parsedDnsQuery.requestedRecordType;
    }

    private static boolean hasMatchingQuestionRecordClass(DnsQueryMessage parsedDnsQuery,
            DnsWireFormatName responseQuestionName, byte[] dnsResponseBytes) {

        return DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes,
            responseQuestionName.encodedDomainNameEndOffset + RECORD_CLASS_OFFSET)
                == parsedDnsQuery.requestedRecordClass;
    }

    public static void validateCompleteResponse(byte[] dnsQueryBytes, byte[] dnsResponseBytes)
            throws IOException {

        int recordByteOffset = validateResponseQuestion(dnsQueryBytes, dnsResponseBytes);

        rejectTruncatedResponse(dnsResponseBytes);

        int numberOfResourceRecords = countResourceRecords(dnsResponseBytes);

        for (int recordIndex = 0; recordIndex < numberOfResourceRecords; recordIndex++) {

            recordByteOffset = validateResourceRecordAndFindNextOffset(
                dnsResponseBytes, recordByteOffset);
        }

        if (recordByteOffset != dnsResponseBytes.length) {
            throw new IOException("Unaccounted DNS trailing data");
        }
    }

    private static void rejectTruncatedResponse(byte[] dnsResponseBytes) throws IOException {

        if ((dnsResponseBytes[FLAGS_BYTE_OFFSET] & TRUNCATED_RESPONSE_FLAG) != 0) {
            throw new IOException("Incomplete DNS response");
        }
    }

    private static int countResourceRecords(byte[] dnsResponseBytes) {

        return DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, ANSWER_COUNT_OFFSET)
            + DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, AUTHORITY_COUNT_OFFSET)
            + DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, ADDITIONAL_COUNT_OFFSET);
    }

    private static int validateResourceRecordAndFindNextOffset(byte[] dnsResponseBytes,
            int recordByteOffset) throws IOException {

        DnsWireFormatName recordOwnerName =
            DnsWireFormatName.readDomainNameFromPacket(dnsResponseBytes, recordByteOffset);

        if (recordOwnerName == null
                || recordOwnerName.encodedDomainNameEndOffset + RECORD_HEADER_BYTES > dnsResponseBytes.length) {
            throw new IOException("Invalid DNS record header");
        }

        int recordType = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, recordOwnerName.encodedDomainNameEndOffset);
        int recordClass = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes,
            recordOwnerName.encodedDomainNameEndOffset + RECORD_CLASS_OFFSET);
        int recordDataLength = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes,
            recordOwnerName.encodedDomainNameEndOffset + RECORD_DATA_LENGTH_OFFSET);

        int recordDataStartOffset = recordOwnerName.encodedDomainNameEndOffset + RECORD_HEADER_BYTES;
        int recordDataEndOffset = recordDataStartOffset + recordDataLength;

        if (recordDataEndOffset > dnsResponseBytes.length) {
            throw new IOException("Invalid DNS record size");
        }

        validateAddressRecordLength(recordClass, recordType, recordDataLength);

        validateNameRecordData(dnsResponseBytes, recordType,
            recordDataStartOffset, recordDataEndOffset);

        return recordDataEndOffset;
    }

    private static void validateAddressRecordLength(int recordClass, int recordType,
            int recordDataLength) throws IOException {

        if (recordClass == INTERNET_RECORD_CLASS && hasInvalidAddressRecordLength(recordType, recordDataLength)) {
            throw new IOException("Invalid DNS address record size");
        }
    }

    private static boolean hasInvalidAddressRecordLength(int recordType, int recordDataLength) {

        return (recordType == IPV4_ADDRESS_RECORD && recordDataLength != IPV4_ADDRESS_RECORD_BYTES)
            || (recordType == IPV6_ADDRESS_RECORD && recordDataLength != IPV6_ADDRESS_RECORD_BYTES);
    }

    private static void validateNameRecordData(byte[] dnsResponseBytes, int recordType,
            int recordDataStartOffset, int recordDataEndOffset) throws IOException {

        if (recordType == NAME_SERVER_RECORD || recordType == CANONICAL_NAME_RECORD
                || recordType == POINTER_RECORD) {

            DnsWireFormatName recordTargetName = DnsWireFormatName.readDomainNameFromPacket(
                dnsResponseBytes, recordDataStartOffset);

            if (recordTargetName == null || recordTargetName.encodedDomainNameEndOffset != recordDataEndOffset) {
                throw new IOException("Invalid DNS name record");
            }
        }
    }
}
