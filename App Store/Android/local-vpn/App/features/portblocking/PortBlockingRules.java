package com.chads.localvpn.forward;

import java.util.HashSet;
import java.util.Set;

final class PortBlockingRules {

    private static final int MINIMUM_PORT_NUMBER = 1;
    private static final int MAXIMUM_PORT_NUMBER = 65535;

    private final Set<Integer> blockedPorts = new HashSet<>();

    void addBlockedPortNumber(String portNumberText) {

        if (portNumberText == null || !portNumberText.matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Enter a decimal port between 1 and 65535");
        }

        int portNumber = Integer.parseInt(portNumberText);

        if (portNumber < MINIMUM_PORT_NUMBER || portNumber > MAXIMUM_PORT_NUMBER) {
            throw new IllegalArgumentException();
        }

        blockedPorts.add(portNumber);
    }

    boolean isPortNumberBlocked(int portNumber) {

        return blockedPorts.contains(portNumber);
    }
}
