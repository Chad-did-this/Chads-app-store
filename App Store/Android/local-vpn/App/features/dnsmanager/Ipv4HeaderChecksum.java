package com.chads.localvpn.dns;

import static com.chads.localvpn.dns.DnsQueryMessage.readUnsigned16BitValue;

final class Ipv4HeaderChecksum {

    private static final int CHECKSUM_WORD_BITS = 16;
    private static final int CHECKSUM_WORD_BYTES = 2;
    private static final int CHECKSUM_WORD_MASK = 65535;

    private Ipv4HeaderChecksum() {}

    static int calculateIpv4HeaderChecksum(byte[] packetBytes, int checksumStartOffset, int packetByteCount) {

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
