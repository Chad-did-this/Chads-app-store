package com.chad.laptopreplacement.screen;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class VoiceAndTextEntryPage {
    private final ApplicationPageWidgets widgets;
    private final Runnable back;
    private final SavedVoiceAndTextMessages saved;
    private final BluetoothTextMessageSender sender;
    private final SavedMessagesPage history;
    private final AutomaticTypingController automatic = new AutomaticTypingController();
    private EditText input;
    private TypeButtonHoldControl hold;
    private String draft = "";
    private boolean showingHistory;





    public VoiceAndTextEntryPage(ApplicationPageWidgets widgets,BluetoothMouseAndKeyboardController mouse,Runnable back) {
        this.widgets = widgets;
        this.back = back;
        saved = new SavedVoiceAndTextMessages(widgets.activity());
        sender = new BluetoothTextMessageSender(widgets,mouse);
        history = new SavedMessagesPage(widgets,saved,sender);
    }





    public void show(boolean historyOnly) {
        deactivate();
        showingHistory = historyOnly;

        if (historyOnly) {
            history.show(() -> show(false),back);
            return;
        }

        LinearLayout root = widgets.page(false);
        root.addView(widgets.button("Back to Mouse",back));
        root.addView(widgets.button("Saved messages",() -> show(true)));
        root.addView(widgets.label("Voice / Text",24));

        input = new EditText(widgets.activity());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setTextColor(android.graphics.Color.WHITE);
        input.setHintTextColor(0xffb0b0b0);
        input.setHint("Use your keyboard microphone or type");
        input.setMinLines(3);
        input.setText(draft);
        input.setSelection(input.length());
        root.addView(input);

        LinearLayout actions = new LinearLayout(widgets.activity());
        Button type = widgets.button("Type",this::manualType);
        actions.addView(type,new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(widgets.button("Save",this::manualSave),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);

        Switch toggle = new Switch(widgets.activity());
        toggle.setText("Automatic typing");
        root.addView(toggle);
        TextView status = widgets.label("",13);
        root.addView(status);

        automatic.attach(input,toggle,status,this::sendAutomatically);
        hold = new TypeButtonHoldControl(type,automatic::toggle);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text,int start,int count,int after) {}

            @Override public void onTextChanged(CharSequence text,int start,int before,int count) {
                automatic.edited();
            }

            @Override public void afterTextChanged(Editable text) {
                draft = text.toString();
            }
        });

        focusKeyboard(input);
    }





    private void manualType() {
        if (input == null) return;

        automatic.cancelPending();
        if (automatic.enabled()) {
            sendAutomatically();
        } else {
            String value = input.getText().toString();
            if (!value.trim().isEmpty()) sender.type(value);
        }
    }





    private void manualSave() {
        if (input == null) return;

        String value = input.getText().toString();
        if (value.trim().isEmpty()) return;

        saved.save(value);
        Toast.makeText(widgets.activity(),"Saved message",Toast.LENGTH_SHORT).show();
    }





    private void sendAutomatically() {
        if (input == null) return;

        String value = input.getText().toString();
        if (value.trim().isEmpty() || !sender.type(value)) return;

        saved.save(value);
        automatic.clearInput();
        draft = "";
    }





    private void focusKeyboard(EditText editor) {
        editor.requestFocus();
        editor.postDelayed(() -> {
            InputMethodManager ime = (InputMethodManager)widgets.activity().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (ime != null && editor.isAttachedToWindow() && editor.hasFocus()) {
                ime.showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT);
            }
        },200);
    }





    boolean backFromHistory() {
        if (!showingHistory) return false;

        show(false);
        return true;
    }





    void suspend() {
        if (hold != null) hold.cancel();
        automatic.suspend();
    }





    void resume() {
        automatic.resume();
    }





    void deactivate() {
        suspend();
        automatic.detach();

        if (input != null) draft = input.getText().toString();

        input = null;
        hold = null;
        showingHistory = false;
    }
}
