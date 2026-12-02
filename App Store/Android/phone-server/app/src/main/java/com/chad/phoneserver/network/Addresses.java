package com.chad.phoneserver.network;

import java.net.*;
import java.util.*;

public final class Addresses {
    private Addresses() {}

    public static boolean privateAddress(InetAddress address) {
        if (!(address instanceof Inet4Address)) return false;
        byte[] b = address.getAddress();
        int a = b[0] & 255, c = b[1] & 255;
        return a == 10 || (a == 172 && c >= 16 && c <= 31) || (a == 192 && c == 168);
    }

    public static List<String> choices() {
        List<String> result = new ArrayList<>();
        result.add("127.0.0.1");
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return result;
            while (interfaces.hasMoreElements()) {
                NetworkInterface nic = interfaces.nextElement();
                if (!nic.isUp() || nic.isLoopback()) continue;
                String name = nic.getName().toLowerCase(Locale.ROOT);
                if (!(name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") || name.startsWith("eth"))) continue;
                Enumeration<InetAddress> addresses = nic.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (privateAddress(address) && !result.contains(address.getHostAddress())) result.add(address.getHostAddress());
                }
            }
        } catch (Exception ignored) {}
        return result;
    }
}
