package android.os;

import java.util.HashMap;

public final class Bundle {
    private final HashMap<String,Object> values = new HashMap<>();
    public void putBoolean(String key, boolean value) { values.put(key, value); }
    public boolean getBoolean(String key, boolean fallback) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean)value : fallback;
    }
    public void putString(String key, String value) { values.put(key, value); }
    public String getString(String key) {
        Object value = values.get(key);
        return value instanceof String ? (String)value : null;
    }
}
