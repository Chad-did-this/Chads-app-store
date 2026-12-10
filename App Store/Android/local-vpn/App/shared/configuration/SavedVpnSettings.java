package com.chads.localvpn.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class SavedVpnSettings {

    private final SharedPreferences savedVpnPreferences;

    public SavedVpnSettings(Context applicationContext) {
        savedVpnPreferences = applicationContext.getSharedPreferences(VpnSettingsPreferenceKeys.PREFERENCE_STORE_NAME, Context.MODE_PRIVATE);
    }

    public String getSavedOperatingMode() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.OPERATING_MODE_KEY, VpnSettingsPreferenceKeys.DEFAULT_MODE);
    }

    public VpnConfiguration loadSavedVpnConfiguration() {
        return new VpnConfiguration(savedVpnPreferences.getAll());
    }

    public String getSavedDomainBlockingRules() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.DOMAIN_BLOCKING_RULES_KEY, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public String getSavedIpAndPortBlockingRules() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.IP_AND_PORT_BLOCKING_RULES_KEY, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public void saveIpAndPortBlockingRules(String ipAndPortBlockingRules) {
        savedVpnPreferences.edit()
            .putString(VpnSettingsPreferenceKeys.IP_AND_PORT_BLOCKING_RULES_KEY, ipAndPortBlockingRules)
            .apply();
    }

    public String getSavedDnsResolverAddress() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.DNS_RESOLVER_ADDRESS_KEY, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
    }

    public Set<String> getSavedBlockedApplicationPackages() {
        return new HashSet<>(savedVpnPreferences.getStringSet(VpnSettingsPreferenceKeys.BLOCKED_APPLICATION_PACKAGES_KEY, Set.of()));
    }

    public void saveVpnSettings(String selectedOperatingMode, String domainBlockingRules, String dnsResolverAddress, Set<String> blockedApplicationPackages) {
        savedVpnPreferences.edit()
            .putString(VpnSettingsPreferenceKeys.OPERATING_MODE_KEY, selectedOperatingMode)
            .putString(VpnSettingsPreferenceKeys.DOMAIN_BLOCKING_RULES_KEY, domainBlockingRules)
            .putString(VpnSettingsPreferenceKeys.DNS_RESOLVER_ADDRESS_KEY, dnsResolverAddress)
            .putStringSet(VpnSettingsPreferenceKeys.BLOCKED_APPLICATION_PACKAGES_KEY, new HashSet<>(blockedApplicationPackages))
            .apply();
    }
}
