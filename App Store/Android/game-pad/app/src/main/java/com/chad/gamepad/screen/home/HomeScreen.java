package com.chad.gamepad.screen.home;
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

import java.util.function.Consumer;

public final class HomeScreen {
    public static TextView show(Activity activity,UiControls ui,String message,boolean keyboardOnly,
            Runnable start,Runnable restart,Runnable discover,Runnable chooseDevice,Runnable playAction,Runnable editAction,
            Runnable settings,Runnable disconnect,Runnable keyboardTest,Consumer<Boolean> modeChanged) {
        ScrollView scroll=new ScrollView(activity);LinearLayout page=ui.column();scroll.addView(page);
        page.addView(ui.label("Game Pad",24));TextView status=ui.label(message,14);page.addView(status);
        LinearLayout row=new LinearLayout(activity);
        row.addView(ui.button("Start Bluetooth",start));row.addView(ui.button("Make discoverable",discover));
        row.addView(ui.button("Paired devices",chooseDevice));page.addView(row);
        page.addView(ui.button("Restart Bluetooth after forgetting PC",restart));
        LinearLayout play=new LinearLayout(activity);
        play.addView(ui.button("Play",playAction));play.addView(ui.button("Edit layout",editAction));
        play.addView(ui.button("Settings",settings));play.addView(ui.button("Disconnect",disconnect));page.addView(play);
        page.addView(ui.label("First use or mode change: remove the pairing on BOTH the computer and Android. Restart Bluetooth in this app, make discoverable, then pair from the PC. Old mouse pairings are rejected.",12));
        CheckBox keyboardMode=new CheckBox(activity);
        keyboardMode.setText("Keyboard only (test without mouse reports)");
        keyboardMode.setChecked(keyboardOnly);
        keyboardMode.setOnCheckedChangeListener((view,checked)->{
            modeChanged.accept(checked);
        });
        page.addView(keyboardMode);
        page.addView(ui.button("Test keyboard keys",keyboardTest));
        page.addView(ui.label("Left stick: movement   •   Right pad: look   •   Aim / Shoot: mouse buttons",13));
        activity.setContentView(scroll);
        return status;

    }
}
