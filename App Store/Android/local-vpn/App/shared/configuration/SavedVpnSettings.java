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

    public String mode() {
        return preferences.getString(VpnSettingsPreferenceKeys.MODE, VpnSettingsPreferenceKeys.DEFAULT_MODE);
    }

    public VpnConfiguration snapshot() {
        return new VpnConfiguration(preferences.getAll());
    }

    public String domains() {
        return preferences.getString(VpnSettingsPreferenceKeys.DOMAINS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public String destinations() {
        return preferences.getString(VpnSettingsPreferenceKeys.DESTINATIONS, VpnSettingsPreferenceKeys.DEFAULT_RULES);
    }

    public void saveDestinations(String rules) {
        preferences.edit().putString(VpnSettingsPreferenceKeys.DESTINATIONS, rules).apply();
    }

    public String resolver() {
        return preferences.getString(VpnSettingsPreferenceKeys.RESOLVER, VpnSettingsPreferenceKeys.DEFAULT_RESOLVER);
    }

    public Set<String> apps() {
        return new HashSet<>(preferences.getStringSet(VpnSettingsPreferenceKeys.APPS, Set.of()));
    }

    public void save(String mode, String domains, String resolver, Set<String> apps) {
        preferences.edit()
            .putString(VpnSettingsPreferenceKeys.MODE, mode)
            .putString(VpnSettingsPreferenceKeys.DOMAINS, domains)
            .putString(VpnSettingsPreferenceKeys.RESOLVER, resolver)
            .putStringSet(VpnSettingsPreferenceKeys.APPS, new HashSet<>(apps))
            .apply();
    }
}
