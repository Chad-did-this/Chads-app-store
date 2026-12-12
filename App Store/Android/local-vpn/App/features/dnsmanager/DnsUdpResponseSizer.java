package com.chads.localvpn.dns;

import java.io.IOException;
import java.util.Arrays;

public final class DnsUdpResponseSizer {

    private static final int LEGACY_UDP_PAYLOAD_BYTES = 512;
    private static final int DNS_HEADER_BYTES = 12;
    private static final int RESOURCE_RECORD_HEADER_BYTES = 10;
    private static final int OPT_RECORD_TYPE = 41;
    private static final int EMPTY_OPT_RECORD_BYTES = 11;
    private static final int TRUNCATED_RESPONSE_FLAG = 2;
    private static final int AUTHENTICATED_DATA_FLAG = 32;

    private DnsUdpResponseSizer() {}

    public static byte[] limitResponseToClientBudget(byte[] query, byte[] response,
            int maximumPacketPayloadBytes) throws IOException {

        DnsQueryMessage parsedQuery = DnsQueryMessage.parseDnsQuery(query);

        if (parsedQuery == null || maximumPacketPayloadBytes < LEGACY_UDP_PAYLOAD_BYTES) {
            throw new IOException("Invalid DNS UDP reply budget or query");
        }

        int queryOptOffset = findOptRecordOffset(query, parsedQuery.questionEndByteOffset);
        int advertisedPayloadBytes = queryOptOffset < 0 ? LEGACY_UDP_PAYLOAD_BYTES
            : Math.max(LEGACY_UDP_PAYLOAD_BYTES, DnsQueryMessage.readUnsigned16BitValue(query, queryOptOffset + 2));
        int replyBudgetBytes = Math.min(advertisedPayloadBytes, maximumPacketPayloadBytes);

        DnsResponseValidator.validateCompleteResponse(query, response);

        if (response.length <= replyBudgetBytes) {
            return response;
        }

        byte[] truncatedResponse = Arrays.copyOf(query,
            parsedQuery.questionEndByteOffset + (queryOptOffset < 0 ? 0 : EMPTY_OPT_RECORD_BYTES));

        truncatedResponse[2] = (byte) (response[2] | TRUNCATED_RESPONSE_FLAG);
        truncatedResponse[3] = (byte) (response[3] & ~AUTHENTICATED_DATA_FLAG);
        Arrays.fill(truncatedResponse, 6, DNS_HEADER_BYTES, (byte) 0);

        if (queryOptOffset >= 0) {
            appendTruncatedResponseOptRecord(query, response, parsedQuery, queryOptOffset,
                maximumPacketPayloadBytes, truncatedResponse);
        }

        return truncatedResponse;
    }

    private static void appendTruncatedResponseOptRecord(byte[] query, byte[] response,
            DnsQueryMessage parsedQuery, int queryOptOffset, int responderPayloadBytes,
            byte[] truncatedResponse) throws IOException {

        int responseQuestionEnd = DnsResponseValidator.validateResponseQuestion(query, response);
        int responseOptOffset = findOptRecordOffset(response, responseQuestionEnd);
        int optStart = parsedQuery.questionEndByteOffset;
        DnsQueryMessage.writeUnsigned16BitValue(truncatedResponse, 10, 1);
        DnsQueryMessage.writeUnsigned16BitValue(truncatedResponse, optStart + 1, OPT_RECORD_TYPE);
        DnsQueryMessage.writeUnsigned16BitValue(truncatedResponse, optStart + 3, responderPayloadBytes);

        if (responseOptOffset >= 0) {
            System.arraycopy(response, responseOptOffset + 4, truncatedResponse, optStart + 5, 4);
        } else {
            truncatedResponse[optStart + 7] = (byte) (query[queryOptOffset + 6] & 128);
        }
    }

    private static int findOptRecordOffset(byte[] message, int recordOffset) throws IOException {

        int answerCount = DnsQueryMessage.readUnsigned16BitValue(message, 6);
        int authorityCount = DnsQueryMessage.readUnsigned16BitValue(message, 8);
        int additionalCount = DnsQueryMessage.readUnsigned16BitValue(message, 10);
        int recordCount = answerCount + authorityCount + additionalCount;
        int optRecordOffset = -1;

        for (int recordIndex = 0; recordIndex < recordCount; recordIndex++) {
            DnsWireFormatName owner = DnsWireFormatName.readDomainNameFromPacket(message, recordOffset);

            if (owner == null || owner.encodedDomainNameEndOffset + RESOURCE_RECORD_HEADER_BYTES > message.length) {
                throw new IOException("Invalid DNS record header");
            }

            int headerOffset = owner.encodedDomainNameEndOffset;
            int dataLength = DnsQueryMessage.readUnsigned16BitValue(message, headerOffset + 8);
            int dataStart = headerOffset + RESOURCE_RECORD_HEADER_BYTES;
            int dataEnd = dataStart + dataLength;

            if (dataEnd > message.length) {
                throw new IOException("Invalid DNS record length");
            }

            if (DnsQueryMessage.readUnsigned16BitValue(message, headerOffset) == OPT_RECORD_TYPE) {
                if (optRecordOffset >= 0 || recordIndex < answerCount + authorityCount
                        || message[recordOffset] != 0 || headerOffset != recordOffset + 1) {
                    throw new IOException("Invalid or duplicate DNS OPT record");
                }

                validateOptOptions(message, dataStart, dataEnd);
                optRecordOffset = headerOffset;
            }

            recordOffset = dataEnd;
        }

        if (recordOffset != message.length) {
            throw new IOException("Unaccounted DNS query data");
        }

        return optRecordOffset;
    }

    private static void validateOptOptions(byte[] message, int optionOffset, int dataEnd) throws IOException {

        while (optionOffset < dataEnd) {
            if (optionOffset + 4 > dataEnd) {
                throw new IOException("Incomplete DNS OPT option");
            }

            int optionLength = DnsQueryMessage.readUnsigned16BitValue(message, optionOffset + 2);
            optionOffset += 4 + optionLength;

            if (optionOffset > dataEnd) {
                throw new IOException("Incomplete DNS OPT option data");
            }
        }
    }
}
