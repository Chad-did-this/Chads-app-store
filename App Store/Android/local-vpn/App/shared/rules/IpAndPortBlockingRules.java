package com.chads.localvpn.forward;

import java.net.InetAddress;

public final class IpAndPortBlockingRules {

    private static final String PORT_RULE_PREFIX = "port:";

    private final PortBlockingRules portBlockingRules = new PortBlockingRules();
    private final IpAddressBlockingRules ipAddressBlockingRules = new IpAddressBlockingRules();

    public IpAndPortBlockingRules(String destinationRulesText) {

        for (String destinationRuleEntry : destinationRulesText.split("[\\s,]+")) {
            if (destinationRuleEntry.isEmpty()) {
                continue;
            }

            try {
                addDestinationBlockingRule(destinationRuleEntry);
            } catch (Exception error) {
                throw new IllegalArgumentException("Invalid IP or port rule: " + destinationRuleEntry, error);
            }
        }
    }

    public boolean isDestinationBlockedByIpOrPort(InetAddress destinationIpAddress, int destinationPort) {

        return portBlockingRules.isPortNumberBlocked(destinationPort) || ipAddressBlockingRules.isIpAddressBlocked(destinationIpAddress);
    }

    private void addDestinationBlockingRule(String destinationRuleEntry) throws java.net.UnknownHostException {

        if (destinationRuleEntry.startsWith(PORT_RULE_PREFIX)) {

            portBlockingRules.addBlockedPortNumber(destinationRuleEntry.substring(PORT_RULE_PREFIX.length()));

        } else {

            ipAddressBlockingRules.addBlockedIpAddress(destinationRuleEntry);
        }
    }
}
