package com.chads.localvpn.data;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class VpnConfiguration {
    public final VpnMode mode;
    public final String domains;
    public final String destinations;
    public final String resolver;
    public final Set<String> apps;

    public VpnConfiguration(Map<String, ?> saved) {
        mode = VpnMode.parse(text(saved, PreferenceKeys.MODE, PreferenceKeys.DEFAULT_MODE));
        domains = text(saved, PreferenceKeys.DOMAINS, PreferenceKeys.DEFAULT_RULES);
        destinations = text(saved, PreferenceKeys.DESTINATIONS, PreferenceKeys.DEFAULT_RULES);
        resolver = text(saved, PreferenceKeys.RESOLVER, PreferenceKeys.DEFAULT_RESOLVER);
        Object raw = saved.get(PreferenceKeys.APPS);
        Set<String> selected = new HashSet<>();
        if (raw != null) {
            if (!(raw instanceof Set<?>)) {
                throw new IllegalArgumentException("Invalid saved app selection");
            }
            for (Object entry : (Set<?>) raw) {
                if (!(entry instanceof String)) {
                    throw new IllegalArgumentException("Invalid saved package identity");
                }
                selected.add((String) entry);
            }
        }
        apps = Collections.unmodifiableSet(selected);
    }

    private static String text(Map<String, ?> saved, String key, String fallback) {
        Object value = saved.get(key);
        if (value == null) {
            return fallback;
        }

        if (!(value instanceof String)) {
            throw new IllegalArgumentException("Invalid saved " + key);
        }
        return (String) value;
    }
}
