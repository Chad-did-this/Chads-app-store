package com.chads.localvpn.forward;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Set;

final class IpAddressBlockingRules {

    private final Set<InetAddress> blockedIpAddresses = new HashSet<>();

    void addBlockedIpAddress(String ipAddressText) throws UnknownHostException {

        if (!looksLikeNumericIpAddress(ipAddressText)) {
            throw new IllegalArgumentException();
        }

        blockedIpAddresses.add(InetAddress.getByName(ipAddressText));
    }

    boolean isIpAddressBlocked(InetAddress destinationIpAddress) {

        return blockedIpAddresses.contains(destinationIpAddress);
    }

    private boolean looksLikeNumericIpAddress(String ipAddressText) {

        return ipAddressText.matches("[0-9.]+|[0-9a-fA-F:]+")
            && (ipAddressText.contains(".") || ipAddressText.contains(":"));
    }
}
