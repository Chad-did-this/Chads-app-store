package com.chads.localvpn.dns;

import java.util.LinkedHashSet;
import java.net.IDN;
import java.util.Locale;
import java.util.Set;

public final class DomainBlockingRules {

    private static final int MAXIMUM_RULE_TEXT_CHARACTERS = 262144;
    private static final int MAXIMUM_RULE_ENTRIES = 4096;
    private final Set<String> blockedDomainNames = new LinkedHashSet<>();

    public DomainBlockingRules(String domainRulesText) {

        if (domainRulesText == null || domainRulesText.length() > MAXIMUM_RULE_TEXT_CHARACTERS) {
            throw new IllegalArgumentException("Domain rules must fit within 262144 characters");
        }

        int ruleEntryCount = 0;

        for (String domainRuleEntry : domainRulesText.split("[\\s,]+")) {
            if (domainRuleEntry.isEmpty()) {
                continue;
            }

            if (++ruleEntryCount > MAXIMUM_RULE_ENTRIES) {
                throw new IllegalArgumentException("Use at most 4096 domain entries");
            }

            String normalizedDomainName = canonicalizeDomainRule(domainRuleEntry);

            if (!isSupportedDomainRule(normalizedDomainName)) {
                throw new IllegalArgumentException("Invalid domain rule: " + domainRuleEntry);
            }

            blockedDomainNames.add(normalizedDomainName);
        }
    }

    private static String canonicalizeDomainRule(String domainRuleEntry) {

        String normalized = normalizeDomainName(domainRuleEntry);
        StringBuilder asciiDomainName = new StringBuilder();

        for (String label : normalized.split("\\.", -1)) {
            String asciiLabel = label.matches("[a-z0-9_-]+") ? label : IDN.toASCII(label, IDN.USE_STD3_ASCII_RULES);

            if (asciiLabel.isEmpty() || asciiLabel.length() > 63) {
                throw new IllegalArgumentException("Domain labels must contain 1 to 63 bytes");
            }

            if (asciiDomainName.length() > 0) {
                asciiDomainName.append('.');
            }

            asciiDomainName.append(asciiLabel.toLowerCase(Locale.ROOT));
        }

        if (asciiDomainName.length() > 253) {
            throw new IllegalArgumentException("Domain name exceeds 253 bytes");
        }

        return asciiDomainName.toString();
    }

    public String getCanonicalRulesText() {

        return String.join("\n", blockedDomainNames);
    }

    private static String normalizeDomainName(String domainName) {

        return domainName.trim()
            .toLowerCase(Locale.ROOT)
            .replaceFirst("^\\*\\.", "")
            .replaceFirst("\\.$", "");
    }

    private static boolean isSupportedDomainRule(String domainName) {

        return !domainName.isEmpty() && domainName.matches("[a-z0-9_-]+(\\.[a-z0-9_-]+)*");
    }

    public boolean isDomainBlocked(String requestedDomainName) {

        String domainNameToCheck = normalizeDomainName(requestedDomainName);

        while (!domainNameToCheck.isEmpty()) {

            if (blockedDomainNames.contains(domainNameToCheck)) {
                return true;
            }

            int firstDomainSeparatorIndex = domainNameToCheck.indexOf('.');

            if (firstDomainSeparatorIndex < 0) {
                return false;
            }

            domainNameToCheck = domainNameToCheck.substring(firstDomainSeparatorIndex + 1);
        }

        return false;
    }
}
