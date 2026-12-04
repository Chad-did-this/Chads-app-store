package com.chad.gamepad.screen.settings;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.layout.HudLayout;
import com.chad.gamepad.layout.model.Bubble;
import com.chad.gamepad.connection.BluetoothGamePad;
import com.chad.gamepad.screen.shared.UiControls;

public final class SettingsScreen {
    private final Activity activity;
    private final HudLayout layout;
    private final BluetoothGamePad pad;
    private final UiControls ui;
    private final Consumer<Boolean> changeMode;
    public SettingsScreen(Activity activity,HudLayout layout,BluetoothGamePad pad,UiControls ui,Consumer<Boolean> changeMode) {
        this.activity=activity;this.layout=layout;this.pad=pad;this.ui=ui;this.changeMode=changeMode;
    }

    public void show() {
        LinearLayout box=ui.column();
        SeekBar sensitivity=ui.slider(box,"Mouse sensitivity",48,Math.round(layout.sensitivity*10)-2);
        SeekBar dead=ui.slider(box,"Movement dead zone",40,Math.round(layout.deadZone*100)-10);
        List<String> rates=Arrays.asList("60","90","120","140","160","180","200","220","240");
        Spinner rate=ui.spinner(box,"Report rate (Hz)",rates,String.valueOf(layout.rate));
        List<String> modes=Arrays.asList("Keyboard + mouse","Keyboard only");
        Spinner mode=ui.spinner(box,"Bluetooth mode",modes,pad.isKeyboardOnly()?modes.get(1):modes.get(0));
        box.addView(ui.label("Changing Bluetooth mode requires a fresh pairing on both devices.",12));
        ScrollView scroll=new ScrollView(activity);
        scroll.addView(box);
        new AlertDialog.Builder(activity).setTitle("Settings").setView(scroll).setPositiveButton("Save",(d,w)->{
            layout.sensitivity=(2+sensitivity.getProgress())/10f;layout.deadZone=(10+dead.getProgress())/100f;
            layout.rate=Integer.parseInt(rate.getSelectedItem().toString());pad.setReportRate(layout.rate);layout.save();
            changeMode.accept(mode.getSelectedItemPosition()==1);
        }).setNegativeButton("Cancel",null).show();
    }

}
