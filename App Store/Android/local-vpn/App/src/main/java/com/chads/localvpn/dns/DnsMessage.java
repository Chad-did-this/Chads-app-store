package com.chads.localvpn.dns;

import java.util.Arrays;

public final class DnsMessage {
    public final String name;
    public final int questionEnd;
    private DnsMessage(String name, int questionEnd) { this.name = name; this.questionEnd = questionEnd; }
    public static DnsMessage parse(byte[] data) {
        if (data.length < 17 || (data[2] & 0xf8) != 0 || u16(data, 4) != 1) return null;
        int p = 12;
        StringBuilder name = new StringBuilder();
        while (p < data.length) {
            int n = data[p++] & 255;
            if (n == 0) {
                if (p + 4 > data.length || name.length() == 0 || name.length() > 253) return null;
                return new DnsMessage(name.toString(), p + 4);
            }
            if (n > 63 || p + n > data.length || name.length() + n > 253) return null;
            if (name.length() > 0) name.append('.');
            for (int i = 0; i < n; i++) {
                int ch = data[p++] & 255;
                if (ch < 33 || ch > 126 || ch == '.') return null;
                name.append((char) ch);
            }
        }
        return null;
    }
    public byte[] failure(byte[] query, int code) {
        byte[] reply = Arrays.copyOf(query, questionEnd);
        reply[2] = (byte)(0x80 | (query[2] & 1));
        reply[3] = (byte)(0x80 | code);
        Arrays.fill(reply, 6, 12, (byte)0);
        return reply;
    }
    public static int u16(byte[] data, int index) { return ((data[index] & 255) << 8) | (data[index + 1] & 255); }
    public static void put16(byte[] data, int index, int value) { data[index] = (byte)(value >>> 8); data[index + 1] = (byte)value; }
}
