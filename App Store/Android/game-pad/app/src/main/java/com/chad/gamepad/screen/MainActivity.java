package com.chad.gamepad.screen;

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

import android.bluetooth.*;
import com.chad.gamepad.connection.pairing.PairingController;
import com.chad.gamepad.screen.home.HomeScreen;
import com.chad.gamepad.screen.play.GameHud;
import com.chad.gamepad.screen.editor.LayoutEditor;
import com.chad.gamepad.screen.settings.SettingsScreen;

public final class MainActivity extends Activity {
    private BluetoothGamePad pad;
    private HudLayout layout;
    private GameHud hud;
    private TextView status;
    private String message="Start Bluetooth to connect.";
    private UiControls ui;
    private PairingController pairing;
    private LayoutEditor editor;
    private SettingsScreen settings;
    private static final int BG=UiControls.BG;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        BluetoothManager manager=getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        layout=new HudLayout(this);
        pad=new BluetoothGamePad(this,adapter,this::showStatus);
        pad.setReportRate(layout.rate);
        ui=new UiControls(this);
        pairing=new PairingController(this,adapter,pad,this::showStatus);
        editor=new LayoutEditor(this,layout,ui,()->{if(hud!=null)hud.invalidate();});
        settings=new SettingsScreen(this,layout,pad,ui,this::changeMode);
        home();
    }

    private void fullscreen(boolean value) {
        getWindow().getDecorView().setSystemUiVisibility(value?5894:0);
    }

    private void home() {
        if(hud!=null)hud.cancel();
        hud=null;fullscreen(false);
        pad.release();
        status=HomeScreen.show(this,ui,message,pairing::start,pairing::restart,pairing::discover,
            pairing::chooseDevice,()->showHud(false),()->showHud(true),settings::show,pad::disconnect);
    }

    private void changeMode(boolean value) {
        if(pad.isKeyboardOnly()==value)return;
        pairing.reset();pad.setKeyboardOnly(value);
        showStatus("Mode changed. Forget both devices in Bluetooth settings, restart Bluetooth here, then pair again.");
    }

    private void showHud(boolean edit) {
        if(hud!=null) hud.cancel();
        status=null;fullscreen(true);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(BG);
        hud=new GameHud(this,layout,pad,edit,editor);
        frame.addView(hud,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER);
        top.addView(ui.button(edit?"Done":"Menu",this::home));
        if(edit) {
            top.addView(ui.button("+ Bubble",()->editor.bubble(null)));
            top.addView(ui.button("Reset",()->new AlertDialog.Builder(this).setMessage("Restore the default layout?")
                .setPositiveButton("Reset",(d,w)->{layout.reset();layout.save();hud.invalidate();}).setNegativeButton("Cancel",null).show()));
        }
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        frame.addView(top,p);setContentView(frame);
        if(edit) Toast.makeText(this,"Drag to move. Tap to change a binding or size.",Toast.LENGTH_SHORT).show();
    }


    private void showStatus(String value) {
        message=value;if(status!=null)status.setText(value);
        if(pad!=null&&!pad.connected()&&hud!=null)hud.cancel();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        pairing.onRequestPermissionsResult(request,permissions,result);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        pairing.onActivityResult(request,result,data);
    }
    @Override public void onBackPressed(){if(hud!=null)home();else super.onBackPressed();}
    @Override protected void onResume(){super.onResume();if(pairing!=null)pairing.resume();}
    @Override protected void onPause(){if(hud!=null)hud.cancel();if(pad!=null)pad.release();super.onPause();}
    @Override protected void onDestroy(){if(pad!=null)pad.close();super.onDestroy();}
}
