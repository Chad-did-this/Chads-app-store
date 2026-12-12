package com.chads.localvpn.forward;

import java.net.InetAddress;
import com.chads.localvpn.core.rules.NumericIpAddressParser;
import java.util.LinkedHashSet;
import java.util.Set;

public final class IpAndPortBlockingRules {

    public enum DestinationBlockReason {

        NONE,
        IP_ADDRESS,
        PORT
    }

    private static final int MAXIMUM_RULE_TEXT_CHARACTERS = 262144;
    private static final int MAXIMUM_RULE_ENTRIES = 4096;
    private final Set<String> canonicalRuleEntries = new LinkedHashSet<>();

    private static final String PORT_RULE_PREFIX = "port:";

    private final PortBlockingRules portBlockingRules = new PortBlockingRules();
    private final IpAddressBlockingRules ipAddressBlockingRules = new IpAddressBlockingRules();

    public IpAndPortBlockingRules(String destinationRulesText) {

        if (destinationRulesText == null || destinationRulesText.length() > MAXIMUM_RULE_TEXT_CHARACTERS) {
            throw new IllegalArgumentException("IP and port rules must fit within 262144 characters");
        }

        int ruleEntryCount = 0;

        for (String destinationRuleEntry : destinationRulesText.split("[\\s,]+")) {
            if (destinationRuleEntry.isEmpty()) {
                continue;
            }

            if (++ruleEntryCount > MAXIMUM_RULE_ENTRIES) {
                throw new IllegalArgumentException("Use at most 4096 IP and port entries");
            }

            try {
                addDestinationBlockingRule(destinationRuleEntry);
            } catch (Exception error) {
                throw new IllegalArgumentException("Invalid IP or port rule: " + destinationRuleEntry, error);
            }
        }
    }

    public boolean isDestinationBlockedByIpOrPort(InetAddress destinationIpAddress, int destinationPort) {

        return getDestinationBlockReason(destinationIpAddress, destinationPort) != DestinationBlockReason.NONE;
    }

    public DestinationBlockReason getDestinationBlockReason(InetAddress destinationIpAddress, int destinationPort) {

        if (portBlockingRules.isPortNumberBlocked(destinationPort)) {
            return DestinationBlockReason.PORT;
        }

        if (ipAddressBlockingRules.isIpAddressBlocked(destinationIpAddress)) {
            return DestinationBlockReason.IP_ADDRESS;
        }

        return DestinationBlockReason.NONE;
    }

    public String getCanonicalRulesText() {

        return String.join("\n", canonicalRuleEntries);
    }

    private void addDestinationBlockingRule(String destinationRuleEntry) throws java.net.UnknownHostException {

        if (destinationRuleEntry.startsWith(PORT_RULE_PREFIX)) {

            String portText = destinationRuleEntry.substring(PORT_RULE_PREFIX.length());
            portBlockingRules.addBlockedPortNumber(portText);
            canonicalRuleEntries.add(PORT_RULE_PREFIX + Integer.parseInt(portText));

        } else {

            InetAddress address = NumericIpAddressParser.parseNumericIpAddress(destinationRuleEntry);
            ipAddressBlockingRules.addBlockedIpAddress(address.getHostAddress());
            canonicalRuleEntries.add(address.getHostAddress());
        }
    }
}
