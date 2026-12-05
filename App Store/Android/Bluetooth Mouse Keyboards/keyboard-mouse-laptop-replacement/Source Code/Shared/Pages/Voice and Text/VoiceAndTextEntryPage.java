package com.chad.laptopreplacement.screen;

import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONArray;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class VoiceAndTextEntryPage {
    private final ApplicationPageWidgets widgets;
    private final Runnable back;
    private final SavedVoiceAndTextMessages saved;
    private final BluetoothTextMessageSender sender;

    public VoiceAndTextEntryPage(ApplicationPageWidgets widgets,BluetoothMouseAndKeyboardController mouse,Runnable back) {
        this.widgets=widgets;
        this.back=back;
        saved=new SavedVoiceAndTextMessages(widgets.activity());
        sender=new BluetoothTextMessageSender(widgets, mouse);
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
                if(!value.trim().isEmpty()) { saved.save(value); show(true); }
            }));
            root.addView(widgets.button("Save and type",()->{
                String value=input.getText().toString();
                if(!value.trim().isEmpty()) { saved.save(value); sender.type(value); }
            }));
            input.requestFocus();
            input.postDelayed(()-> {
                InputMethodManager ime=(InputMethodManager)widgets.activity().getSystemService(Context.INPUT_METHOD_SERVICE);
                if(ime!=null && input.isAttachedToWindow() && input.hasFocus()) ime.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
            },200);
        }
        root.addView(widgets.button(historyOnly?"New text":"Saved messages",()->show(!historyOnly)));
        JSONArray items=saved.history();
        for(int i=0;i<items.length();i++) {
            String item=items.optString(i);
            int index=i;
            android.widget.Button bubble=widgets.button(item,()->sender.type(item));
            bubble.setOnLongClickListener(v->{
                new android.app.AlertDialog.Builder(widgets.activity()).setMessage("Delete this saved message?")
                    .setPositiveButton("Delete",(d,w)->{
                        saved.delete(index); show(historyOnly);
                    }).setNegativeButton("Cancel",null).show();
                return true;
            });
            root.addView(bubble);
        }
    }
}
