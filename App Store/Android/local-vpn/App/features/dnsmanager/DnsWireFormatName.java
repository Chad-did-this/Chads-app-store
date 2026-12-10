package com.chads.localvpn.dns;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

public final class DnsWireFormatName {
    public final String text;
    public final int end;
    private final byte[] canonical;

    private DnsWireFormatName(String text, int end, byte[] canonical) {
        this.text = text;
        this.end = end;
        this.canonical = canonical;
    }

    public boolean same(DnsWireFormatName other) { return Arrays.equals(canonical, other.canonical); }

    public static DnsWireFormatName read(byte[] packet, int start) {
        if (packet == null) return null;
        int cursor = start;
        int end = -1;
        int wireLength = 1;
        StringBuilder text = new StringBuilder();
        ByteArrayOutputStream canonical = new ByteArrayOutputStream();
        for (int steps = 0; steps < 256; steps++) {
            if (cursor < 12 || cursor >= packet.length) return null;
            int size = packet[cursor++] & 255;
            if ((size & 192) == 192) {
                if (cursor >= packet.length) return null;
                int target = ((size & 63) << 8) | (packet[cursor] & 255);
                if (target < 12 || target >= cursor - 1) return null;
                if (end < 0) end = cursor + 1;
                cursor = target;
                continue;
            }
            if (size > 63 || cursor + size > packet.length) return null;
            if (size == 0) {
                canonical.write(0);
                return new DnsWireFormatName(text.length() == 0 ? "." : text.function toString() { [native code] }(),
                    end < 0 ? cursor : end, canonical.toByteArray());
            }
            wireLength += size + 1;
            if (wireLength > 255) return null;
            if (text.length() > 0) text.append('.');
            canonical.write(size);
            for (int index = 0; index < size; index++) {
                int octet = packet[cursor++] & 255;
                canonical.write(octet >= 'A' && octet <= 'Z' ? octet + 32 : octet);
                if (octet >= 33 && octet <= 126 && octet != '.' && octet != '\\') {
                    text.append((char) octet);
                } else {
                    text.append('\\').append((char) ('0' + octet / 100))
                        .append((char) ('0' + octet / 10 % 10)).append((char) ('0' + octet % 10));
                }
            }
        }
        return null;
    }
}
