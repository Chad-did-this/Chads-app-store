package com.chads.localvpn.dns;

import java.io.IOException;

public final class DnsResponseValidator {
    private DnsResponseValidator() {}

    public static int validateResponseQuestion(byte[] dnsQueryBytes, byte[] dnsResponseBytes) throws IOException {
        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(dnsQueryBytes);
        if (parsedDnsQuery == null || dnsResponseBytes == null || dnsResponseBytes.length < 17 || dnsResponseBytes.length > 65535
                || (dnsResponseBytes[2] & 128) == 0 || (dnsResponseBytes[2] & 120) != (dnsQueryBytes[2] & 120)
                || DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, 0) != DnsQueryMessage.readUnsigned16BitValue(dnsQueryBytes, 0)
                || DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, 4) != 1) {
            throw new IOException("DNS response header mismatch");
        }
        DnsWireFormatName responseQuestionName = DnsWireFormatName.readDomainNameFromPacket(dnsResponseBytes, 12);
        if (responseQuestionName == null || responseQuestionName.end + 4 > dnsResponseBytes.length || !parsedDnsQuery.questionName.hasSameCanonicalDomainName(responseQuestionName)
                || DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, responseQuestionName.end) != parsedDnsQuery.type
                || DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, responseQuestionName.end + 2) != parsedDnsQuery.questionClass) {
            throw new IOException("DNS response question mismatch");
        }
        return responseQuestionName.end + 4;
    }

    public static void validateCompleteResponse(byte[] dnsQueryBytes, byte[] dnsResponseBytes) throws IOException {
        int recordByteOffset = validateResponseQuestion(dnsQueryBytes, dnsResponseBytes);

        if ((dnsResponseBytes[2] & 2) != 0) {

            throw new IOException("Incomplete DNS response");

        }

        int numberOfResourceRecords = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, 6) + DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, 8)
            + DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, 10);

        for (int recordIndex = 0; recordIndex < numberOfResourceRecords; recordIndex++) {
            DnsWireFormatName recordOwnerName = DnsWireFormatName.readDomainNameFromPacket(dnsResponseBytes, recordByteOffset);
            if (recordOwnerName == null || recordOwnerName.end + 10 > dnsResponseBytes.length) {
                throw new IOException("Invalid DNS record header");
            }

            int recordType = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, recordOwnerName.end);
            int recordClass = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, recordOwnerName.end + 2);
            int recordDataLength = DnsQueryMessage.readUnsigned16BitValue(dnsResponseBytes, recordOwnerName.end + 8);

            recordByteOffset = recordOwnerName.end + 10;
            int recordDataEndOffset = recordByteOffset + recordDataLength;
            if (recordDataEndOffset > dnsResponseBytes.length) {
                throw new IOException("Invalid DNS record size");
            }
            if (recordClass == 1 && ((recordType == 1 && recordDataLength != 4) || (recordType == 28 && recordDataLength != 16))) {
                throw new IOException("Invalid DNS address record size");
            }
            if (recordType == 2 || recordType == 5 || recordType == 12) {
                DnsWireFormatName recordTargetName = DnsWireFormatName.readDomainNameFromPacket(dnsResponseBytes, recordByteOffset);
                if (recordTargetName == null || recordTargetName.end != recordDataEndOffset) {
                    throw new IOException("Invalid DNS name record");
                }
            }

            recordByteOffset = recordDataEndOffset;
        }
        if (recordByteOffset != dnsResponseBytes.length) {
            throw new IOException("Unaccounted DNS trailing data");
        }
    }
}
