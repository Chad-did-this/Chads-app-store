package com.chads.localvpn.dns;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class DomainBlockingRules {
    private final Set<String> blocked = new HashSet<>();

    public DomainBlockingRules(String text) {
        for (String row : text.split("[\\s,]+")) {
            String domain = normalize(row);
            if (!domain.isEmpty() && domain.matches("[a-z0-9_-]+(\\.[a-z0-9_-]+)*")) {
                blocked.add(domain);
            }
        }
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\*\\.", "").replaceFirst("\\.$", "");
    }

    public boolean blocks(String name) {
        String value = normalize(name);
        while (!value.isEmpty()) {
            if (blocked.contains(value)) {
                return true;
            }

            int dot = value.indexOf('.');
            if (dot < 0) {
                return false;
            }

            value = value.substring(dot + 1);
        }
        return false;
    }
}
