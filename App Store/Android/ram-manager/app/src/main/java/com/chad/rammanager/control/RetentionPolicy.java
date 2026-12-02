package com.chad.rammanager.control;

import android.content.SharedPreferences;

public final class RetentionPolicy {
    private final SharedPreferences preferences;

    public RetentionPolicy(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public synchronized String apply(IRamControl service, int limit) throws Exception {
        if (limit != 64 && limit != 128 && limit != 256) return "Unsupported preset";
        if (!preferences.contains("original")) {
            String value = service.readLimit();
            if (value == null || !value.matches("null|[0-9]{1,4}")) return "Could not read original setting: " + value;
            if (!value.equals("null") && (Integer.parseInt(value) < 1 || Integer.parseInt(value) > 1024)) return "Original setting outside safe restore range. No change made.";
            if (!preferences.edit().putString("original", value).commit()) return "Backup failed. No change made.";
        }
        return service.writeLimit(limit);
    }

    public synchronized String restore(IRamControl service) throws Exception {
        String original = preferences.getString("original", null);
        if (original == null) return "No saved setting to restore.";
        String result = original.equals("null") ? service.clearLimit() : service.writeLimit(Integer.parseInt(original));
        if (result.startsWith("OK:")) preferences.edit().remove("original").commit();
        return result;
    }
}