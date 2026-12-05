package com.chad.laptopreplacement.screen;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;

final class SavedVoiceAndTextMessages {
    private final SharedPreferences saved;

    SavedVoiceAndTextMessages(Context context) {
        saved=context.getSharedPreferences("voice_bubbles",0);
    }



    JSONArray history() {
        try { return new JSONArray(saved.getString("items","[]")); }
        catch(Exception e) { return new JSONArray(); }
    }



    void save(String value) {
        JSONArray old=history(), next=new JSONArray();
        next.put(value);
        for(int i=0;i<Math.min(old.length(),99);i++) next.put(old.optString(i));
        saved.edit().putString("items",next.toString()).apply();
    }



    void delete(int index) {
        JSONArray list=history();
        list.remove(index);
        saved.edit().putString("items",list.toString()).apply();
    }
}
