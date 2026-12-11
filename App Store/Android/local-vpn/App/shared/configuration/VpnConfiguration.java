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

        operatingMode = VpnOperatingMode.parseSavedOperatingMode(readSavedTextPreference(savedPreferences,
            VpnSettingsPreferenceKeys.OPERATING_MODE_KEY, VpnSettingsPreferenceKeys.DEFAULT_VPN_OPERATING_MODE));
        domainBlockingRulesText = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DOMAIN_BLOCKING_RULES_KEY,
            VpnSettingsPreferenceKeys.DEFAULT_BLOCKING_RULES_TEXT);
        ipAndPortBlockingRulesText = readSavedTextPreference(savedPreferences,
            VpnSettingsPreferenceKeys.IP_AND_PORT_BLOCKING_RULES_KEY, VpnSettingsPreferenceKeys.DEFAULT_BLOCKING_RULES_TEXT);
        dnsResolverAddress = readSavedTextPreference(savedPreferences, VpnSettingsPreferenceKeys.DNS_RESOLVER_ADDRESS_KEY,
            VpnSettingsPreferenceKeys.DEFAULT_DNS_RESOLVER_ADDRESS);

        blockedApplicationPackages = loadSavedBlockedApplicationPackages(savedPreferences);
    }

    private static Set<String> loadSavedBlockedApplicationPackages(Map<String, ?> savedPreferences) {

        Object savedApplicationSelection = savedPreferences.get(VpnSettingsPreferenceKeys.BLOCKED_APPLICATION_PACKAGES_KEY);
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
        return Collections.unmodifiableSet(selectedApplicationPackages);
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
