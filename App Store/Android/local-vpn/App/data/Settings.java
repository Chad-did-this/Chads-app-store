package com.chads.localvpn.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class Settings {
    private final SharedPreferences prefs;
    public Settings(Context context) { prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE); }
    public String mode() { return prefs.getString("mode", "full"); }
    public VpnConfiguration snapshot() { return new VpnConfiguration(prefs.getAll()); }
    public String domains() { return prefs.getString("domains", ""); }
    public String destinations() { return prefs.getString("destinations", ""); }
    public void saveDestinations(String rules) { prefs.edit().putString("destinations",rules).apply(); }
    public String resolver() { return prefs.getString("resolver", "1.1.1.1"); }
    public Set<String> apps() { return new HashSet<>(prefs.getStringSet("apps", Set.of())); }
    public void save(String mode, String domains, String resolver, Set<String> apps) {
        prefs.edit().putString("mode", mode).putString("domains", domains).putString("resolver", resolver).putStringSet("apps", new HashSet<>(apps)).apply();
    }
}
