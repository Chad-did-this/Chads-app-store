package com.chads.localvpn.shared.rules;

import java.util.ArrayList;
import java.util.List;
import com.chads.localvpn.forward.IpAndPortBlockingRules;

public final class IpAndPortBlockingRuleEditor {

    private static final String PORT_RULE_PREFIX = "port:";

    private IpAndPortBlockingRuleEditor() {}

    public static String extractRulesForSelectedBlockingType(String savedCombinedBlockingRules, boolean isPortRuleEditor) {

        List<String> rulesForSelectedType = new ArrayList<>();

        for (String ruleEntry : savedCombinedBlockingRules.split("[\\s,]+")) {

            if (!ruleEntry.isEmpty() && isPortRule(ruleEntry) == isPortRuleEditor) {

                rulesForSelectedType.add(formatRuleForEditor(ruleEntry, isPortRuleEditor));
            }
        }

        return String.join("\n", rulesForSelectedType);
    }

    private static String formatRuleForEditor(String ruleEntry, boolean isPortRuleEditor) {

        return isPortRuleEditor ? ruleEntry.substring(PORT_RULE_PREFIX.length()) : ruleEntry;
    }

    public static String replaceRulesForSelectedBlockingType(String savedCombinedBlockingRules,
            String editedBlockingRules, boolean isPortRuleEditor) {

        List<String> combinedRules = preserveRulesOfOtherType(savedCombinedBlockingRules, isPortRuleEditor);

        appendEditedRules(combinedRules, editedBlockingRules, isPortRuleEditor);

        String updatedCombinedBlockingRules = String.join("\n", combinedRules);

        new IpAndPortBlockingRules(updatedCombinedBlockingRules);

        return updatedCombinedBlockingRules;
    }

    private static List<String> preserveRulesOfOtherType(String savedCombinedBlockingRules, boolean isPortRuleEditor) {

        List<String> preservedRules = new ArrayList<>();

        for (String ruleEntry : savedCombinedBlockingRules.split("[\\s,]+")) {

            if (!ruleEntry.isEmpty() && isPortRule(ruleEntry) != isPortRuleEditor) {

                preservedRules.add(ruleEntry);
            }
        }

        return preservedRules;
    }

    private static void appendEditedRules(List<String> combinedRules, String editedBlockingRules,
            boolean isPortRuleEditor) {

        for (String ruleEntry : editedBlockingRules.split("[\\s,]+")) {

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
