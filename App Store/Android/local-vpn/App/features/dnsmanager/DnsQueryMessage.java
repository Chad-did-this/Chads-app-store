package com.chads.localvpn.dns;

import java.util.Arrays;

public final class DnsQueryMessage {
    public final String name;
    public final int questionEnd;
    public final int type;
    public final int questionClass;
    final DnsWireFormatName questionName;

    private DnsQueryMessage(DnsWireFormatName name, int type, int questionClass) {
        this.name = name.text;
        questionName = name;
        questionEnd = name.end + 4;
        this.type = type;
        this.questionClass = questionClass;
    }

    public static DnsQueryMessage parse(byte[] data) {
        if (data == null || data.length < 17 || data.length > 65535
                || (data[2] & 0xf8) != 0 || u16(data, 4) != 1) return null;
        DnsWireFormatName name = DnsWireFormatName.read(data, 12);
        if (name == null || name.end + 4 > data.length) return null;
        return new DnsQueryMessage(name, u16(data, name.end), u16(data, name.end + 2));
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
