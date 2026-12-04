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


public final class HomeScreen {
    public static TextView show(Activity activity,UiControls ui,String message,
            Runnable start,Runnable restart,Runnable discover,Runnable chooseDevice,Runnable playAction,Runnable editAction,
            Runnable settings,Runnable disconnect) {
        ScrollView scroll=new ScrollView(activity);LinearLayout page=ui.column();scroll.addView(page);
        page.addView(ui.label("Game Pad",24));TextView status=ui.label(message,14);page.addView(status);
        LinearLayout row=new LinearLayout(activity);
        row.addView(ui.button("Start Bluetooth",start));row.addView(ui.button("Make discoverable",discover));
        row.addView(ui.button("Paired devices",chooseDevice));page.addView(row);
        page.addView(ui.button("Restart Bluetooth",restart));
        LinearLayout play=new LinearLayout(activity);
        play.addView(ui.button("Play",playAction));play.addView(ui.button("Edit layout",editAction));
        play.addView(ui.button("Settings",settings));play.addView(ui.button("Disconnect",disconnect));page.addView(play);
        page.addView(ui.label("Left stick: movement   •   Right pad: look   •   Aim / Shoot: mouse buttons",13));
        activity.setContentView(scroll);
        return status;

    }
}
