package com.chads.localvpn.forward;

import java.net.InetAddress;

public final class DestinationRules {

    private final PortBlockRules ports = new PortBlockRules();
    private final IpBlockRules addresses = new IpBlockRules();

    public DestinationRules(String text) {
        for (String entry : text.split("[\\s,]+")) {
            if (entry.isEmpty()) {
                continue;
            }

            try {
                if (entry.startsWith("port:")) {
                    ports.add(entry.substring(5));
                } else {
                    addresses.add(entry);
                }
            } catch (Exception error) {
                throw new IllegalArgumentException("Invalid IP or port rule: " + entry, error);
            }
        }
    }

    public boolean blocks(InetAddress address, int port) {
        return ports.blocks(port) || addresses.blocks(address);
    }
}
