package com.chad.gamepad.screen.testing;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.layout.HudLayout;
import com.chad.gamepad.layout.model.Bubble;
import com.chad.gamepad.connection.BluetoothGamePad;
import com.chad.gamepad.screen.shared.UiControls;

public final class KeyboardTestScreen {
    private final Activity activity;
    private final BluetoothGamePad pad;
    private final UiControls ui;
    private final Runnable back;
    private final Set<Integer> testKeys=new HashSet<>();
    public KeyboardTestScreen(Activity activity,BluetoothGamePad pad,UiControls ui,Runnable back) {
        this.activity=activity;this.pad=pad;this.ui=ui;this.back=back;
    }
    public void clear() {testKeys.clear();}

    public void show() {
        LinearLayout page=ui.column();
        page.addView(ui.label("Keyboard test",22));
        page.addView(ui.label("Open Notepad on your computer. Press these buttons. They must type letters, not scroll.",14));
        LinearLayout row=new LinearLayout(activity);
        String[] names={"W","A","S","D","R","Space"};
        for(String name:names) {
            int key=Bindings.OPTIONS.get(name);
            Button b=new Button(activity);b.setText(name);b.setAllCaps(false);
            b.setOnTouchListener((v,event)->{
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN) {testKeys.add(key);b.setPressed(true);}
                else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL) {testKeys.remove(key);b.setPressed(false);}
                else return true;
                pad.state(testKeys,0);
                return true;
            });
            row.addView(b,new LinearLayout.LayoutParams(0,ui.dp(64),1));
        }
        page.addView(row);
        page.addView(ui.button("Back",back));activity.setContentView(page);
    }

}
