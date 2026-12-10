package com.chads.localvpn.dns;

import java.io.IOException;
import java.net.InetAddress;

public final class DnsResolverAddressParser {
    private DnsResolverAddressParser() {}

    public static InetAddress parse(String address) throws IOException {
        if (address == null || !address.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            throw new IOException("Resolver must be an IPv4 address");
        }
        String[] parts = address.split("\\.");
        byte[] raw = new byte[4];
        for (int index = 0; index < raw.length; index++) {
            int value = Integer.parseInt(parts[index]);
            if (value > 255) {
                throw new IOException("Invalid resolver IP");
            }
            raw[index] = (byte) value;
        }
        return InetAddress.getByAddress(raw);
    }
}
