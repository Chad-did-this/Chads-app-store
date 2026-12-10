package com.chads.localvpn.data;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class VpnConfiguration {
    public final VpnOperatingMode operatingMode;
    public final String domainBlockingRulesText;
    public final String ipAndPortBlockingRulesText;
    public final String dnsResolverAddress;
    public final Set<String> blockedApplicationPackages;

    public VpnConfiguration(Map<String, ?> savedPreferences) {
        operatingMode = VpnOperatingMode.parse(readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.MODE, VpnSettingsPreferenceKeys.DEFAULT_MODE));
        domainBlockingRulesText = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DOMAINS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
        ipAndPortBlockingRulesText = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DESTINATIONS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
        dnsResolverAddress = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.RESOLVER, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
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
        blockedApplicationPackages = Collections.unmodifiableSet(selectedApplicationPackages);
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
