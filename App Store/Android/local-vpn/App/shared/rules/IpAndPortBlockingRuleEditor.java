package com.chads.localvpn.shared.rules;

import java.util.ArrayList;
import java.util.List;
import com.chads.localvpn.forward.IpAndPortBlockingRules;

public final class IpAndPortBlockingRuleEditor {
    private IpAndPortBlockingRuleEditor() {}

    public static String extractRulesForSelectedBlockingType(String rules, boolean ports) {
        List<String> selected = new ArrayList<>();
        for (String token : rules.split("[\\s,]+")) {
            if (!token.isEmpty() && token.startsWith("port:") == ports)
                selected.add(ports ? token.substring(5) : token);
        }
        return String.join("\n", selected);
    }

    public static String replaceRulesForSelectedBlockingType(String existing, String input, boolean ports) {
        List<String> combined = new ArrayList<>();
        for (String token : existing.split("[\\s,]+")) {
            if (!token.isEmpty() && token.startsWith("port:") != ports) combined.add(token);
        }
        for (String token : input.split("[\\s,]+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (ports) {
                String number = token.startsWith("port:") ? token.substring(5) : token;
                if (!number.matches("[0-9]{1,5}")) {
                    throw new IllegalArgumentException("Invalid port: " + token);
                }
                combined.add("port:" + number);
            } else {
                if (token.startsWith("port:")) {
                    throw new IllegalArgumentException("Enter IP addresses only");
                }
                combined.add(token);
            }
        }
        String result = String.join("\n", combined);
        new IpAndPortBlockingRules(result);
        return result;
    }
}
