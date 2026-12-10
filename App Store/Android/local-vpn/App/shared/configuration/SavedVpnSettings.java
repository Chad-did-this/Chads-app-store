package com.chads.localvpn.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class SavedVpnSettings {

    private final SharedPreferences savedVpnPreferences;

    public SavedVpnSettings(Context applicationContext) {
        savedVpnPreferences = applicationContext.getSharedPreferences(VpnSettingsPreferenceKeys.STORE, Context.MODE_PRIVATE);
    }

    public String getSavedOperatingMode() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.MODE, VpnSettingsPreferenceKeys.DEFAULT_MODE);
    }

    public VpnConfiguration loadSavedVpnConfiguration() {
        return new VpnConfiguration(savedVpnPreferences.getAll());
    }

    public String getSavedDomainBlockingRules() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.DOMAINS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public String getSavedIpAndPortBlockingRules() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.DESTINATIONS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public void saveIpAndPortBlockingRules(String ipAndPortBlockingRules) {
        savedVpnPreferences.edit()
            .putString(VpnSettingsPreferenceKeys.DESTINATIONS, ipAndPortBlockingRules)
            .apply();
    }

    public String getSavedDnsResolverAddress() {
        return savedVpnPreferences.getString(VpnSettingsPreferenceKeys.RESOLVER, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
    }

    public Set<String> getSavedBlockedApplicationPackages() {
        return new HashSet<>(savedVpnPreferences.getStringSet(VpnSettingsPreferenceKeys.APPS, Set.of()));
    }

    public void saveVpnSettings(String selectedOperatingMode, String domainBlockingRules, String dnsResolverAddress, Set<String> blockedApplicationPackages) {
        savedVpnPreferences.edit()
            .putString(VpnSettingsPreferenceKeys.MODE, selectedOperatingMode)
            .putString(VpnSettingsPreferenceKeys.DOMAINS, domainBlockingRules)
            .putString(VpnSettingsPreferenceKeys.RESOLVER, dnsResolverAddress)
            .putStringSet(VpnSettingsPreferenceKeys.APPS, new HashSet<>(blockedApplicationPackages))
            .apply();
    }
}
