package com.chad.bluetoothmouse;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import com.chad.bluetoothmouse.bluetooth.BluetoothMouse;
import com.chad.bluetoothmouse.mouse.Trackpad;
import java.util.List;

public final class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BluetoothMouse mouse;
    private TextView status;
    private Button discover, paired, disconnect;
    private Trackpad pad;
    private boolean requestedStart;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(16,20,27));
        getWindow().setNavigationBarColor(Color.rgb(16,20,27));
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        mouse = new BluetoothMouse(this, adapter, this::showStatus);
        buildScreen();
        showStatus(adapter == null ? "This device has no Bluetooth adapter." : "Press Start mouse mode.");
    }

    private int dp(float value) { return Math.round(value*getResources().getDisplayMetrics().density); }

    private TextView label(String text, int size) {
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(Color.rgb(224,232,243));
        return v;
    }

    private Button button(String title, Runnable action) {
        Button b=new Button(this);
        b.setText(title); b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildScreen() {
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackgroundColor(Color.rgb(16,20,27));
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v,insets) -> {
                android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);
                return insets;
            });
        }
        root.addView(label("Chad's Bluetooth Mouse",24));
        status=label("",14);
        status.setPadding(0,dp(6),0,dp(5));
        root.addView(status);
        LinearLayout actions=new LinearLayout(this);
        actions.addView(button("Start mouse",this::start),new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(button("Stop",() -> { requestedStart=false; mouse.stop(); showStatus("Mouse mode stopped."); }),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);
        LinearLayout pairing=new LinearLayout(this);
        discover=button("Make discoverable",this::discover);
        paired=button("Paired devices",this::chooseDevice);
        pairing.addView(discover,new LinearLayout.LayoutParams(0,-2,1));
        pairing.addView(paired,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(pairing);
        disconnect=button("Disconnect",() -> mouse.disconnect());
        root.addView(disconnect);
        pad=new Trackpad(this,mouse);
        root.addView(pad,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout clicks=new LinearLayout(this);
        clicks.addView(clickButton("Left / drag",1),new LinearLayout.LayoutParams(0,-2,1));
        clicks.addView(clickButton("Right",2),new LinearLayout.LayoutParams(0,-2,1));
        clicks.addView(clickButton("Middle",4),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(clicks);
        LinearLayout scroll=new LinearLayout(this);
        scroll.addView(button("Scroll up",() -> mouse.scroll(1)),new LinearLayout.LayoutParams(0,-2,1));
        scroll.addView(button("Scroll down",() -> mouse.scroll(-1)),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(scroll);
        TextView sensitivity=label("Sensitivity: 1.5×",13);
        root.addView(sensitivity);
        SeekBar speed=new SeekBar(this);
        speed.setMax(35); speed.setProgress(10);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                float gain=0.5f+value/10f;
                pad.sensitivity(gain);
                sensitivity.setText(String.format(java.util.Locale.US,"Sensitivity: %.1f×",gain));
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        root.addView(speed);
        TextView help=label("Pair from the other device's Bluetooth settings. Keep this app open. No receiver app needed.",12);
        help.setGravity(Gravity.CENTER);
        root.addView(help);
        setContentView(root);
    }

    private Button clickButton(String text,int mask) {
        Button b=new Button(this);
        b.setText(text); b.setAllCaps(false);
        b.setOnTouchListener((v,e) -> {
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN) { mouse.setButton(mask,true); v.setPressed(true); return true; }
            if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                mouse.setButton(mask,false); v.setPressed(false);
                if(e.getActionMasked()==MotionEvent.ACTION_UP) v.performClick();
                return true;
            }
            return true;
        });
        b.setOnClickListener(v -> {});
        return b;
    }

    private void showStatus(String message) {
        status.setText(message);
        discover.setEnabled(mouse.ready()&&!mouse.connected());
        paired.setEnabled(mouse.ready()&&!mouse.connected());
        disconnect.setEnabled(mouse.connected());
    }

    private boolean permission() {
        return Build.VERSION.SDK_INT < 31 ||
            (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED &&
             checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }

    private void start() {
        if(adapter==null) { showStatus("Bluetooth is unavailable."); return; }
        if(!permission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},10);
            return;
        }
        if(!adapter.isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),11);
            return;
        }
        requestedStart=true;
        mouse.start();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(request==10) {
            if(permission()) start(); else showStatus("Nearby devices permission is required.");
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==11 && result==RESULT_OK) start();
        if(request==12) {
            if(result>0) {
                mouse.allowPairing(true);
                showStatus("Discoverable as " + adapter.getName() + ". Pair from the receiving device.");
                new android.os.Handler(getMainLooper()).postDelayed(() -> {
                    mouse.allowPairing(false);
                    if(!mouse.connected() && mouse.ready()) showStatus("Pairing window ended. Select a paired device or retry.");
                }, result*1000L);
            } else {
                mouse.allowPairing(false);
                if(!mouse.connected()) showStatus("Discoverability not enabled.");
            }
        }
    }

    private void discover() {
        if(!mouse.ready()) return;
        mouse.allowPairing(true);
        Intent intent=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
        try { startActivityForResult(intent,12); }
        catch(RuntimeException e) { mouse.allowPairing(false); showStatus("Could not open Bluetooth discoverability."); }
    }

    private void chooseDevice() {
        if(!mouse.ready()) return;
        List<BluetoothDevice> devices=mouse.paired();
        if(devices.isEmpty()) { showStatus("No paired devices. Use Make discoverable first."); return; }
        String[] names=new String[devices.size()];
        for(int i=0;i<devices.size();i++) {
            BluetoothDevice d=devices.get(i);
            names[i]=(d.getName()==null?"Bluetooth device":d.getName())+" ("+d.getAddress()+")";
        }
        new AlertDialog.Builder(this).setTitle("Connect to a paired device")
            .setItems(names,(dialog,i)->mouse.connect(devices.get(i)))
            .setNegativeButton("Cancel",null).show();
    }

    @Override protected void onResume() {
        super.onResume();
        if(requestedStart && permission() && adapter!=null && adapter.isEnabled() && !mouse.ready()) mouse.start();
    }

    @Override protected void onStop() {
        super.onStop();
        if(mouse!=null) mouse.release();
    }

    @Override protected void onDestroy() {
        if(mouse!=null) mouse.stop();
        super.onDestroy();
    }
}
