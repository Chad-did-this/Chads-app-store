package com.chad.gyromouse.screen;

import android.content.SharedPreferences;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import org.json.JSONArray;
import com.chad.gyromouse.connection.BluetoothMouse;

public final class TextPage {
    private final ScreenWidgets widgets;
    private final BluetoothMouse mouse;
    private final Runnable back;
    private final SharedPreferences saved;

    public TextPage(ScreenWidgets widgets,BluetoothMouse mouse,Runnable back) {
        this.widgets=widgets;
        this.mouse=mouse;
        this.back=back;
        saved=widgets.activity().getSharedPreferences("voice_bubbles",0);
    }

    private JSONArray history() {
        try { return new JSONArray(saved.getString("items","[]")); }
        catch(Exception e) { return new JSONArray(); }
    }

    private void save(String value) {
        JSONArray old=history(), next=new JSONArray();
        next.put(value);
        for(int i=0;i<Math.min(old.length(),99);i++) next.put(old.optString(i));
        saved.edit().putString("items",next.toString()).apply();
    }

    private void type(String value) {
        String text=value.replace('’','\'').replace('‘','\'').replace('“','"').replace('”','"').replace('—','-').replace('–','-');
        boolean accepted=mouse.typeText(text);
        Toast.makeText(widgets.activity(),accepted?"Typing on computer":"Unable to type: reconnect or use US keyboard characters",Toast.LENGTH_LONG).show();
    }

    public void show(boolean historyOnly) {
        LinearLayout root=widgets.page(false);
        root.addView(widgets.button("Back to Mouse",back));
        if(!historyOnly) {
            EditText input=new EditText(widgets.activity());
            input.setTextColor(android.graphics.Color.WHITE);
            input.setHintTextColor(0xffb0b0b0);
            input.setHint("Use your keyboard microphone or type");
            input.setMinLines(3);
            root.addView(input);
            root.addView(widgets.button("Save",()->{
                String value=input.getText().toString();
                if(!value.trim().isEmpty()) { save(value); show(true); }
            }));
            root.addView(widgets.button("Save and type",()->{
                String value=input.getText().toString();
                if(!value.trim().isEmpty()) { save(value); type(value); }
            }));
            input.requestFocus();
            input.postDelayed(()-> {
                InputMethodManager ime=(InputMethodManager)widgets.activity().getSystemService(Context.INPUT_METHOD_SERVICE);
                if(ime!=null) ime.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
            },200);
        }
        root.addView(widgets.button(historyOnly?"New text":"Saved messages",()->show(!historyOnly)));
        JSONArray items=history();
        for(int i=0;i<items.length();i++) {
            String item=items.optString(i);
            int index=i;
            android.widget.Button bubble=widgets.button(item,()->type(item));
            bubble.setOnLongClickListener(v->{
                new android.app.AlertDialog.Builder(widgets.activity()).setMessage("Delete this saved message?")
                    .setPositiveButton("Delete",(d,w)->{
                        JSONArray list=history(); list.remove(index);
                        saved.edit().putString("items",list.toString()).apply(); show(historyOnly);
                    }).setNegativeButton("Cancel",null).show();
                return true;
            });
            root.addView(bubble);
        }
    }
}
