package com.chads.localvpn.forward;

import java.net.InetAddress;

public final class IpAndPortBlockingRules {

    private final PortBlockingRules ports = new PortBlockingRules();
    private final IpAddressBlockingRules addresses = new IpAddressBlockingRules();

    public IpAndPortBlockingRules(String text) {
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
