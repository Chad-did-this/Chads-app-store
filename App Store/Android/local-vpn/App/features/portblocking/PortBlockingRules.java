package com.chads.localvpn.forward;

import java.util.HashSet;
import java.util.Set;

final class PortBlockingRules {

    private final Set<Integer> blockedPorts = new HashSet<>();

    void add(String number) {
        int port = Integer.parseInt(number);

        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException();
        }

        blockedPorts.add(port);
    }

    boolean blocks(int port) {
        return blockedPorts.contains(port);
    }
}
