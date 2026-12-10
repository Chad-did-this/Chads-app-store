package com.chads.localvpn.forward;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Set;

final class IpAddressBlockingRules {

    private final Set<InetAddress> blockedAddresses = new HashSet<>();

    void add(String address) throws UnknownHostException {
        if (!address.matches("[0-9.]+|[0-9a-fA-F:]+")
                || (!address.contains(".") && !address.contains(":"))) {
            throw new IllegalArgumentException();
        }

        blockedAddresses.add(InetAddress.getByName(address));
    }

    boolean blocks(InetAddress address) {
        return blockedAddresses.contains(address);
    }
}
