package com.chad.laptopreplacement.screen;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;

final class SavedVoiceAndTextMessages {
    private final SharedPreferences saved;





    SavedVoiceAndTextMessages(Context context) {
        saved = context.getSharedPreferences("voice_bubbles",Context.MODE_PRIVATE);
        JSONArray original = read();
        if (original.length() > VoiceMessageHistoryLimit.MAXIMUM_MESSAGES) write(limited(original,null));
    }





    private JSONArray read() {
        try {
            return new JSONArray(saved.getString("items","[]"));
        } catch (Exception failure) {
            return new JSONArray();
        }
    }





    JSONArray history() {
        return limited(read(),null);
    }





    void save(String value) {
        if (value.trim().isEmpty()) return;
        write(limited(read(),value));
    }





    private JSONArray limited(JSONArray old,String newest) {
        JSONArray next = new JSONArray();
        if (newest != null) next.put(newest);

        int count = VoiceMessageHistoryLimit.retainedOldCount(old.length(),newest != null);
        for (int index = 0; index < count; index++) next.put(old.optString(index));

        return next;
    }





    void delete(int index) {
        JSONArray list = history();
        if (index < 0 || index >= list.length()) return;

        list.remove(index);
        write(list);
    }





    private void write(JSONArray messages) {
        saved.edit().putString("items",messages.toString()).apply();
    }
}
