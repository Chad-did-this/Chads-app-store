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
        mode = VpnMode.parse(text(saved, "mode", "full"));
        domains = text(saved, "domains", "");
        destinations = text(saved, "destinations", "");
        resolver = text(saved, "resolver", "1.1.1.1");
        Object raw = saved.get("apps");
        Set<String> selected = new HashSet<>();
        if (raw != null) {
            if (!(raw instanceof Set<?>)) throw new IllegalArgumentException("Invalid saved app selection");
            for (Object entry : (Set<?>) raw) {
                if (!(entry instanceof String)) throw new IllegalArgumentException("Invalid saved package identity");
                selected.add((String) entry);
            }
        }
        apps = Collections.unmodifiableSet(selected);
    }

    private static String text(Map<String, ?> saved, String key, String fallback) {
        Object value = saved.get(key);
        if (value == null) return fallback;
        if (!(value instanceof String)) throw new IllegalArgumentException("Invalid saved " + key);
        return (String) value;
    }
}
