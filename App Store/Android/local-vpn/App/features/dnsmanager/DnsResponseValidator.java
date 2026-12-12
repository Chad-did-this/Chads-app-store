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
    private static final int START_OF_AUTHORITY_RECORD = 6;
    private static final int MAIL_EXCHANGE_RECORD = 15;
    private static final int TEXT_RECORD = 16;
    private static final int SERVICE_RECORD = 33;
    private static final int DELEGATION_NAME_RECORD = 39;
    private static final int OPT_RECORD = 41;
    private static final int MAIL_PREFERENCE_BYTES = 2;
    private static final int SERVICE_METADATA_BYTES = 6;
    private static final int AUTHORITY_NUMERIC_FIELDS_BYTES = 20;
    private static final int OPT_OPTION_HEADER_BYTES = 4;
    private static final int OPT_OPTION_LENGTH_OFFSET = 2;
    private static final int UNSIGNED_BYTE_MASK = 255;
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

        int answerCount = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, ANSWER_COUNT_OFFSET);
        int authorityCount = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, AUTHORITY_COUNT_OFFSET);
        int additionalCount = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, ADDITIONAL_COUNT_OFFSET);
        int firstAdditionalRecordIndex = answerCount + authorityCount;
        int numberOfResourceRecords = firstAdditionalRecordIndex + additionalCount;
        boolean hasOptRecord = false;

        for (int recordIndex = 0; recordIndex < numberOfResourceRecords; recordIndex++) {

            DnsWireFormatName ownerName = DnsWireFormatName.readDomainNameFromPacket(
                dnsResponseBytes, recordByteOffset);

            if (ownerName == null
                    || ownerName.encodedDomainNameEndOffset + RECORD_HEADER_BYTES > dnsResponseBytes.length) {

                throw new IOException("Invalid DNS record header");
            }

            int recordType = DnsQueryMessage.readUnsigned16BitValue(
                dnsResponseBytes, ownerName.encodedDomainNameEndOffset);

            if (recordType == OPT_RECORD) {

                if (hasOptRecord || recordIndex < firstAdditionalRecordIndex
                        || dnsResponseBytes[recordByteOffset] != 0
                        || ownerName.encodedDomainNameEndOffset != recordByteOffset + 1) {

                    throw new IOException("Invalid or duplicate DNS OPT record");
                }

                hasOptRecord = true;
            }

            recordByteOffset = validateResourceRecordAndFindNextOffset(
                dnsResponseBytes, ownerName, recordType);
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

    private static int validateResourceRecordAndFindNextOffset(byte[] dnsResponseBytes,
            DnsWireFormatName recordOwnerName, int recordType) throws IOException {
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

        validateKnownRecordData(dnsResponseBytes, recordType,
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

    private static void validateKnownRecordData(byte[] message, int recordType,
            int dataStart, int dataEnd) throws IOException {

        switch (recordType) {

            case NAME_SERVER_RECORD:
            case CANONICAL_NAME_RECORD:
            case POINTER_RECORD:
            case DELEGATION_NAME_RECORD:
                requireExactName(message, dataStart, dataEnd);
                break;

            case MAIL_EXCHANGE_RECORD:
                requireExactName(message, dataStart + MAIL_PREFERENCE_BYTES, dataEnd);
                break;

            case SERVICE_RECORD:
                requireExactName(message, dataStart + SERVICE_METADATA_BYTES, dataEnd);
                break;

            case START_OF_AUTHORITY_RECORD:
                validateAuthorityRecord(message, dataStart, dataEnd);
                break;

            case TEXT_RECORD:
                validateTextRecord(message, dataStart, dataEnd);
                break;

            case OPT_RECORD:
                validateOptOptions(message, dataStart, dataEnd);
                break;

            default:
                break;
        }
    }

    private static int readBoundedNameEnd(byte[] message, int nameStart,
            int recordEnd) throws IOException {

        if (nameStart >= recordEnd) {

            throw new IOException("Missing DNS record name");
        }

        DnsWireFormatName name = DnsWireFormatName.readDomainNameFromPacket(message, nameStart);

        if (name == null || name.encodedDomainNameEndOffset > recordEnd) {

            throw new IOException("Invalid DNS record name");
        }

        return name.encodedDomainNameEndOffset;
    }

    private static void requireExactName(byte[] message, int nameStart,
            int recordEnd) throws IOException {

        if (readBoundedNameEnd(message, nameStart, recordEnd) != recordEnd) {

            throw new IOException("Unexpected trailing DNS name record data");
        }
    }

    private static void validateAuthorityRecord(byte[] message, int dataStart,
            int dataEnd) throws IOException {

        int primaryServerNameEnd = readBoundedNameEnd(message, dataStart, dataEnd);
        int mailboxNameEnd = readBoundedNameEnd(message, primaryServerNameEnd, dataEnd);

        if (dataEnd - mailboxNameEnd != AUTHORITY_NUMERIC_FIELDS_BYTES) {

            throw new IOException("Invalid DNS SOA numeric fields");
        }
    }

    private static void validateTextRecord(byte[] message, int dataStart,
            int dataEnd) throws IOException {

        if (dataStart == dataEnd) {

            throw new IOException("Missing DNS TXT character string");
        }

        int stringOffset = dataStart;

        while (stringOffset < dataEnd) {

            int stringLength = message[stringOffset++] & UNSIGNED_BYTE_MASK;

            if (stringLength > dataEnd - stringOffset) {

                throw new IOException("Incomplete DNS TXT character string");
            }

            stringOffset += stringLength;
        }
    }

    private static void validateOptOptions(byte[] message, int optionOffset,
            int dataEnd) throws IOException {

        while (optionOffset < dataEnd) {

            if (dataEnd - optionOffset < OPT_OPTION_HEADER_BYTES) {

                throw new IOException("Incomplete DNS OPT option header");
            }

            int optionLength = DnsQueryMessage.readUnsigned16BitValue(
                message, optionOffset + OPT_OPTION_LENGTH_OFFSET);

            optionOffset += OPT_OPTION_HEADER_BYTES;

            if (optionLength > dataEnd - optionOffset) {

                throw new IOException("Incomplete DNS OPT option data");
            }

            optionOffset += optionLength;
        }
    }
}
