package com.chads.localvpn.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class Settings {

    private final SharedPreferences preferences;

    public Settings(Context context) {
        preferences = context.getSharedPreferences(PreferenceKeys.STORE, Context.MODE_PRIVATE);
    }

    public String mode() {
        return preferences.getString(PreferenceKeys.MODE, PreferenceKeys.DEFAULT_MODE);
    }

    public VpnConfiguration snapshot() {
        return new VpnConfiguration(preferences.getAll());
    }

    public String domains() {
        return preferences.getString(PreferenceKeys.DOMAINS, PreferenceKeys.DEFAULT_RULES);
    }

    public String destinations() {
        return preferences.getString(PreferenceKeys.DESTINATIONS, PreferenceKeys.DEFAULT_RULES);
    }

    public void saveDestinations(String rules) {
        preferences.edit().putString(PreferenceKeys.DESTINATIONS, rules).apply();
    }

    public String resolver() {
        return preferences.getString(PreferenceKeys.RESOLVER, PreferenceKeys.DEFAULT_RESOLVER);
    }

    public Set<String> apps() {
        return new HashSet<>(preferences.getStringSet(PreferenceKeys.APPS, Set.of()));
    }

    public void save(String mode, String domains, String resolver, Set<String> apps) {
        preferences.edit()
            .putString(PreferenceKeys.MODE, mode)
            .putString(PreferenceKeys.DOMAINS, domains)
            .putString(PreferenceKeys.RESOLVER, resolver)
            .putStringSet(PreferenceKeys.APPS, new HashSet<>(apps))
            .apply();
    }
}
