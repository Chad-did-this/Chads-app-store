package com.sett.sandboxserver;

import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.Inet6Address;

final class DirectAddress {
    private DirectAddress() {}

    // This is an address candidate, not proof of external reachability.
    static boolean eligible(InetAddress address) {
        if (address == null || address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) return false;
        byte[] bytes = address.getAddress();
        int a = bytes[0] & 255, b = bytes[1] & 255;
        if (address instanceof Inet4Address) {
            int c = bytes[2] & 255;
            return a != 0 && a < 224
                    && !(a == 100 && b >= 64 && b <= 127)
                    && !(a == 192 && b == 0 && (c == 0 || c == 2))
                    && !(a == 192 && b == 88 && c == 99)
                    && !(a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)))
                    && !(a == 203 && b == 0 && c == 113);
        }
        if (address instanceof Inet6Address) {
            return (a & 0xe0) == 0x20
                    && !(a == 0x20 && b == 0x01 && (bytes[2] & 255) == 0x0d && (bytes[3] & 255) == 0xb8)
                    && !(a == 0x3f && b == 0xff && (bytes[2] & 0xf0) == 0);
        }
        return false;
    }
    static String host(InetAddress address) {
        return address.getHostAddress().split("%", 2)[0];
    }
    static String url(String host, int port) {
        return "http://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + port;
    }
}
