package com.chaddidthis.checkout.storage;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.zxing.BarcodeFormat;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BarcodeStore {
    private final SharedPreferences preferences;
    private final List<SavedBarcode> codes = new ArrayList<>();
    private String defaultId;

    public BarcodeStore(Context context) {
        preferences = context.getSharedPreferences("saved_codes", Context.MODE_PRIVATE);
        defaultId = preferences.getString("default_id", "");
        try {
            JSONArray data = new JSONArray(preferences.getString("codes", "[]"));
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.getJSONObject(i);
                codes.add(new SavedBarcode(item.getString("id"), item.getString("name"),
                    item.getString("value"), BarcodeFormat.valueOf(item.getString("format"))));
            }
        } catch (JSONException | IllegalArgumentException exception) {
            throw new IllegalStateException("Could not read saved barcodes", exception);
        }
    }

    public List<SavedBarcode> all() {
        return new ArrayList<>(codes);
    }

    public SavedBarcode primary() {
        for (SavedBarcode code : codes) {
            if (code.id.equals(defaultId)) return code;
        }
        return codes.isEmpty() ? null : codes.get(0);
    }

    public SavedBarcode add(String name, String value, BarcodeFormat format, boolean makePrimary) {
        for (SavedBarcode code : codes) {
            if (code.format == format && code.value.equals(value)) {
                if (makePrimary) setPrimary(code);
                return code;
            }
        }
        SavedBarcode code = new SavedBarcode(UUID.randomUUID().toString(), name, value, format);
        codes.add(code);
        if (codes.size() == 1 || makePrimary) defaultId = code.id;
        persist();
        return code;
    }

    public void setPrimary(SavedBarcode code) {
        defaultId = code.id;
        persist();
    }

    public void delete(SavedBarcode code) {
        codes.removeIf(item -> item.id.equals(code.id));
        if (code.id.equals(defaultId)) {
            defaultId = codes.isEmpty() ? "" : codes.get(0).id;
        }
        persist();
    }

    private void persist() {
        JSONArray data = new JSONArray();
        try {
            for (SavedBarcode code : codes) {
                JSONObject item = new JSONObject();
                item.put("id", code.id);
                item.put("name", code.name);
                item.put("value", code.value);
                item.put("format", code.format.name());
                data.put(item);
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("Could not save barcodes", exception);
        }
        preferences.edit().putString("codes", data.toString()).putString("default_id", defaultId).apply();
    }
}
