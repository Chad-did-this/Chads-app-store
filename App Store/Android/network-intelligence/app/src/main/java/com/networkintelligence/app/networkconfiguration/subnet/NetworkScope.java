package com.networkintelligence.app.networkconfiguration.subnet;

import java.util.ArrayList;
import java.util.List;

public final class NetworkScope {
    public static long number(byte[] bytes) {
        if (bytes.length != 4) throw new IllegalArgumentException("IPv4 required");
        long result = 0;
        for (byte b : bytes) result = (result << 8) | (b & 255);
        return result;
    }


    public static byte[] bytes(long value) {
        return new byte[]{(byte)(value >> 24), (byte)(value >> 16), (byte)(value >> 8), (byte)value};
    }


    public static String format(long n) {
        return ((n >> 24) & 255) + "." + ((n >> 16) & 255) + "." + ((n >> 8) & 255) + "." + (n & 255);
    }


    public static boolean privateAddress(long n) {
        return (n & 0xff000000L) == 0x0a000000L || (n & 0xfff00000L) == 0xac100000L || (n & 0xffff0000L) == 0xc0a80000L;
    }


    public static List<Long> targets(long own, int prefix) {
        if (!privateAddress(own) || prefix < 1 || prefix > 30) return new ArrayList<>();
        int boundedPrefix = Math.max(24, prefix);
        long mask = (0xffffffffL << (32 - boundedPrefix)) & 0xffffffffL;
        long first = own & mask;
        long last = first | (~mask & 0xffffffffL);
        List<Long> result = new ArrayList<>();
        long trueMask = (0xffffffffL << (32 - prefix)) & 0xffffffffL;
        long network = own & trueMask;
        long broadcast = network | (~trueMask & 0xffffffffL);
        for (long ip = first; ip <= last; ip++) {
            if (ip != own && ip != network && ip != broadcast && privateAddress(ip)) result.add(ip);
        }
        return result;
    }
}
