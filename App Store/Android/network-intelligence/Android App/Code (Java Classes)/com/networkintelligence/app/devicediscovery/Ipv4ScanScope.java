package com.networkintelligence.app.devicediscovery;

import java.util.ArrayList;
import java.util.List;

public final class Ipv4ScanScope {
    private static final long IPV4_MASK = 0xffffffffL;


    private Ipv4ScanScope() {
    }


    public static long toNumber(byte[] addressBytes) {
        if (addressBytes == null || addressBytes.length != 4) {
            throw new IllegalArgumentException("An IPv4 address must contain four bytes.");
        }

        long address = 0;

        for (byte addressByte : addressBytes) {
            address = (address << 8) | (addressByte & 0xff);
        }

        return address;
    }


    public static byte[] toBytes(long address) {
        requireIpv4(address);

        return new byte[] {
            (byte) (address >> 24),
            (byte) (address >> 16),
            (byte) (address >> 8),
            (byte) address
        };
    }


    public static String format(long address) {
        requireIpv4(address);

        return ((address >> 24) & 0xff) + "."
            + ((address >> 16) & 0xff) + "."
            + ((address >> 8) & 0xff) + "."
            + (address & 0xff);
    }


    public static boolean isPrivateAddress(long address) {
        if (address < 0 || address > IPV4_MASK) {
            return false;
        }

        boolean privateClassA = (address & 0xff000000L) == 0x0a000000L;
        boolean privateClassB = (address & 0xfff00000L) == 0xac100000L;
        boolean privateClassC = (address & 0xffff0000L) == 0xc0a80000L;

        return privateClassA || privateClassB || privateClassC;
    }


    public static List<Long> targets(long ownAddress, int prefixLength) {
        List<Long> targets = new ArrayList<>();

        if (!isPrivateAddress(ownAddress) || prefixLength < 1 || prefixLength > 30) {
            return targets;
        }

        long subnetMask = subnetMask(prefixLength);
        long subnetAddress = ownAddress & subnetMask;
        long broadcastAddress = subnetAddress | (~subnetMask & IPV4_MASK);

        if (ownAddress == subnetAddress || ownAddress == broadcastAddress) {
            return targets;
        }

        int boundedPrefixLength = Math.max(24, prefixLength);
        long boundedMask = subnetMask(boundedPrefixLength);
        long firstAddress = ownAddress & boundedMask;
        long lastAddress = firstAddress | (~boundedMask & IPV4_MASK);

        for (long address = firstAddress; address <= lastAddress; address++) {
            if (address != ownAddress
                && address != subnetAddress
                && address != broadcastAddress
                && isPrivateAddress(address)) {
                targets.add(address);
            }
        }

        return targets;
    }


    private static long subnetMask(int prefixLength) {
        return (IPV4_MASK << (32 - prefixLength)) & IPV4_MASK;
    }


    private static void requireIpv4(long address) {
        if (address < 0 || address > IPV4_MASK) {
            throw new IllegalArgumentException("IPv4 address is outside its valid range.");
        }
    }
}
