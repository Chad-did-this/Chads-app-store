package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;
import android.widget.Toast;
import android.widget.CheckBox;
import android.widget.EditText;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class KeyboardShortcutsPage {
    private final ApplicationPageWidgets widgets;
    private final BluetoothMouseAndKeyboardController mouse;
    private final Runnable back;

    public KeyboardShortcutsPage(ApplicationPageWidgets widgets,BluetoothMouseAndKeyboardController mouse,Runnable back) {
        this.widgets = widgets;
        this.mouse = mouse;
        this.back = back;
    }

    public void show() {
        LinearLayout root=widgets.page(false);
        root.addView(widgets.button("Back to Mouse",back));
        add(root,"Windows",8,0);
        add(root,"Copy",1,6);
        add(root,"Paste",1,25);
        add(root,"Cut",1,27);
        add(root,"Select all",1,4);
        add(root,"Undo",1,29);
        add(root,"Redo",1,28);
        add(root,"Alt + Tab",4,43);
        add(root,"Task view",8,43);
        add(root,"Desktop",8,7);
        add(root,"File Explorer",8,8);
        add(root,"Lock computer",8,15);
        add(root,"Close window",4,61);
        add(root,"Task Manager",3,41);
        add(root,"Enter",0,40);
        add(root,"Escape",0,41);
        add(root,"Backspace",0,42);
        add(root,"Tab",0,43);
        add(root,"Delete",0,76);
        add(root,"Up",0,82);
        add(root,"Down",0,81);
        add(root,"Left",0,80);
        add(root,"Right",0,79);
        CheckBox ctrl=box(root,"Ctrl"), shift=box(root,"Shift"), alt=box(root,"Alt"), win=box(root,"Windows");
        EditText key=new EditText(widgets.activity());
        key.setHint("A-Z, 0-9, F1-F12, Enter, Tab, Esc");
        root.addView(key);
        root.addView(widgets.button("Send combination",()->{
            String value=key.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);
            int keyUsage=KeyboardShortcutKeyCodeLookup.usage(value);
            int modifiers=(ctrl.isChecked()?1:0)|(shift.isChecked()?2:0)|(alt.isChecked()?4:0)|(win.isChecked()?8:0);
            if(keyUsage==0 && modifiers==0) return;
            if(keyUsage==0 && !value.isEmpty()) { Toast.makeText(widgets.activity(),"Unknown key",Toast.LENGTH_SHORT).show(); return; }
            send(modifiers,keyUsage);
        }));
    }

    private CheckBox box(LinearLayout root,String label) {
        CheckBox checkbox = new CheckBox(widgets.activity());
        checkbox.setText(label);
        root.addView(checkbox);
        return checkbox;
    }

    private void add(LinearLayout root,String label,int keyboardModifiers,int keyUsage) {
        root.addView(widgets.button(label,()->send(keyboardModifiers,keyUsage)));
    }

    private void send(int keyboardModifiers,int keyUsage) {
        if(!mouse.shortcut(keyboardModifiers,keyUsage)) Toast.makeText(widgets.activity(),"Keyboard not connected",Toast.LENGTH_SHORT).show();
    }

}
