package com.chads.localvpn.shared.rules;

import java.util.ArrayList;
import java.util.List;
import com.chads.localvpn.forward.IpAndPortBlockingRules;

public final class IpAndPortBlockingRuleEditor {

    private static final String PORT_RULE_PREFIX = "port:";

    private IpAndPortBlockingRuleEditor() {}

    public static String extractRulesForSelectedBlockingType(String savedRules, boolean isPortRuleEditor) {

        List<String> rulesForSelectedType = new ArrayList<>();

        for (String ruleEntry : savedRules.split("[\\s,]+")) {

            if (!ruleEntry.isEmpty() && isPortRule(ruleEntry) == isPortRuleEditor) {

                rulesForSelectedType.add(isPortRuleEditor
                    ? ruleEntry.substring(PORT_RULE_PREFIX.length()) : ruleEntry);
            }
        }

        return String.join("\n", rulesForSelectedType);
    }

    public static String replaceRulesForSelectedBlockingType(String savedRules,
            String editedRules, boolean isPortRuleEditor) {

        List<String> combinedRules = preserveRulesOfOtherType(savedRules, isPortRuleEditor);

        appendEditedRules(combinedRules, editedRules, isPortRuleEditor);

        String updatedRules = String.join("\n", combinedRules);

        new IpAndPortBlockingRules(updatedRules);

        return updatedRules;
    }

    private static List<String> preserveRulesOfOtherType(String savedRules, boolean isPortRuleEditor) {

        List<String> preservedRules = new ArrayList<>();

        for (String ruleEntry : savedRules.split("[\\s,]+")) {

            if (!ruleEntry.isEmpty() && isPortRule(ruleEntry) != isPortRuleEditor) {

                preservedRules.add(ruleEntry);
            }
        }

        return preservedRules;
    }

    private static void appendEditedRules(List<String> combinedRules, String editedRules,
            boolean isPortRuleEditor) {

        for (String ruleEntry : editedRules.split("[\\s,]+")) {

            if (ruleEntry.isEmpty()) {
                continue;
            }

            if (isPortRuleEditor) {

                combinedRules.add(createPortRuleEntry(ruleEntry));

            } else {

                combinedRules.add(validateIpRuleEntry(ruleEntry));
            }
        }
    }

    private static boolean isPortRule(String ruleEntry) {

        return ruleEntry.startsWith(PORT_RULE_PREFIX);
    }

    private static String createPortRuleEntry(String ruleEntry) {

        String portNumberText = isPortRule(ruleEntry)
            ? ruleEntry.substring(PORT_RULE_PREFIX.length()) : ruleEntry;

        if (!portNumberText.matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Invalid port: " + ruleEntry);
        }

        return PORT_RULE_PREFIX + portNumberText;
    }

    private static String validateIpRuleEntry(String ruleEntry) {

        if (isPortRule(ruleEntry)) {
            throw new IllegalArgumentException("Enter IP addresses only");
        }

        return ruleEntry;
    }
}
