package com.chads.localvpn.dns;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class DomainBlockingRules {

    private final Set<String> blockedDomainNames = new HashSet<>();

    public DomainBlockingRules(String domainRulesText) {

        for (String domainRuleEntry : domainRulesText.split("[\\s,]+")) {

            String normalizedDomainName = normalizeDomainName(domainRuleEntry);

            if (isSupportedDomainRule(normalizedDomainName)) {

                blockedDomainNames.add(normalizedDomainName);
            }
        }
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
