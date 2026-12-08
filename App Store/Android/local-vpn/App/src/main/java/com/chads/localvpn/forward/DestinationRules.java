package com.chads.localvpn.forward;

import java.net.InetAddress;
import java.util.HashSet;
import java.util.Set;

public final class DestinationRules {
    private final Set<Integer> ports = new HashSet<>();
    private final Set<InetAddress> addresses = new HashSet<>();

    public DestinationRules(String text) {
        for (String entry : text.split("[\\s,]+")) {
            if (entry.isEmpty()) continue;
            try {
                if (entry.startsWith("port:")) {
                    int port = Integer.parseInt(entry.substring(5));
                    if (port < 1 || port > 65535) throw new IllegalArgumentException();
                    ports.add(port);
                } else {
                    if (!entry.matches("[0-9.]+|[0-9a-fA-F:]+") || (!entry.contains(".") && !entry.contains(":"))) throw new IllegalArgumentException();
                    addresses.add(InetAddress.getByName(entry));
                }
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid IP or port rule: " + entry, e);
            }
        }
    }

    public boolean blocks(InetAddress address, int port) {
        return ports.contains(port) || addresses.contains(address);
    }
}
