package com.chads.localvpn.data;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class VpnConfiguration {
    public final VpnOperatingMode mode;
    public final String domains;
    public final String destinations;
    public final String resolver;
    public final Set<String> apps;

    public VpnConfiguration(Map<String, ?> savedPreferences) {
        mode = VpnOperatingMode.parse(readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.MODE, VpnSettingsPreferenceKeys.DEFAULT_MODE));
        domains = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DOMAINS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
        destinations = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DESTINATIONS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
        resolver = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.RESOLVER, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
        Object savedApplicationSelection = savedPreferences.get(VpnSettingsPreferenceKeys.APPS);
        Set<String> selectedApplicationPackages = new HashSet<>();
        if (savedApplicationSelection != null) {
            if (!(savedApplicationSelection instanceof Set<?>)) {
                throw new IllegalArgumentException("Invalid saved app selection");
            }
            for (Object savedPackageEntry : (Set<?>) savedApplicationSelection) {
                if (!(savedPackageEntry instanceof String)) {
                    throw new IllegalArgumentException("Invalid saved package identity");
                }
                selectedApplicationPackages.add((String) savedPackageEntry);
            }
        }
        apps = Collections.unmodifiableSet(selectedApplicationPackages);
    }

    private static String readSavedTextPreference(Map<String, ?> savedPreferences, String preferenceKey, String defaultPreferenceValue) {
        Object savedPreferenceValue = savedPreferences.get(preferenceKey);
        if (savedPreferenceValue == null) {
            return defaultPreferenceValue;
        }

        if (!(savedPreferenceValue instanceof String)) {
            throw new IllegalArgumentException("Invalid saved " + preferenceKey);
        }
        return (String) savedPreferenceValue;
    }
}
