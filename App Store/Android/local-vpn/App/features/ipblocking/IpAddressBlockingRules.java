package com.chads.localvpn.forward;

import java.net.InetAddress;
import com.chads.localvpn.core.rules.NumericIpAddressParser;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Set;

final class IpAddressBlockingRules {

    private final Set<InetAddress> blockedIpAddresses = new HashSet<>();

    void addBlockedIpAddress(String ipAddressText) throws UnknownHostException {

        blockedIpAddresses.add(NumericIpAddressParser.parseNumericIpAddress(ipAddressText));
    }

    boolean isIpAddressBlocked(InetAddress destinationIpAddress) {

        return blockedIpAddresses.contains(destinationIpAddress);
    }

}
