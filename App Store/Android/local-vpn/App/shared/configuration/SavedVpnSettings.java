package com.chads.localvpn.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class SavedVpnSettings {

    private final SharedPreferences preferences;

    public SavedVpnSettings(Context context) {
        preferences = context.getSharedPreferences(VpnSettingsPreferenceKeys.STORE, Context.MODE_PRIVATE);
    }

    public String getSavedOperatingMode() {
        return preferences.getString(VpnSettingsPreferenceKeys.MODE, VpnSettingsPreferenceKeys.DEFAULT_MODE);
    }

    public VpnConfiguration loadSavedVpnConfiguration() {
        return new VpnConfiguration(preferences.getAll());
    }

    public String getSavedDomainBlockingRules() {
        return preferences.getString(VpnSettingsPreferenceKeys.DOMAINS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public String getSavedIpAndPortBlockingRules() {
        return preferences.getString(VpnSettingsPreferenceKeys.DESTINATIONS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public void saveIpAndPortBlockingRules(String ipAndPortBlockingRules) {
        preferences.edit().putString(VpnSettingsPreferenceKeys.DESTINATIONS, ipAndPortBlockingRules).apply();
    }

    public String getSavedDnsResolverAddress() {
        return preferences.getString(VpnSettingsPreferenceKeys.RESOLVER, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
    }

    public Set<String> getSavedBlockedApplicationPackages() {
        return new HashSet<>(preferences.getStringSet(VpnSettingsPreferenceKeys.APPS, Set.of()));
    }

    public void saveVpnSettings(String selectedOperatingMode, String domainBlockingRules, String dnsResolverAddress, Set<String> blockedApplicationPackages) {
        preferences.edit()
            .putString(VpnSettingsPreferenceKeys.MODE, selectedOperatingMode)
            .putString(VpnSettingsPreferenceKeys.DOMAINS, domainBlockingRules)
            .putString(VpnSettingsPreferenceKeys.RESOLVER, dnsResolverAddress)
            .putStringSet(VpnSettingsPreferenceKeys.APPS, new HashSet<>(blockedApplicationPackages))
            .apply();
    }
}
