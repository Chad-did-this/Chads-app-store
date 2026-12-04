package com.chad.gyromouse.screen;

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
import android.view.WindowManager;
import com.chad.gyromouse.connection.BluetoothMouse;
import java.util.List;

public final class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BluetoothMouse mouse;
    private GyroScreen screen;
    private boolean requestedStart;





    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(16, 20, 27));
        getWindow().setNavigationBarColor(Color.rgb(16, 20, 27));
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        mouse = new BluetoothMouse(this, adapter, this::showStatus);
        screen = new GyroScreen(this, mouse, this::start, this::stop,
                this::discover, this::chooseDevice);
        showStatus(adapter == null ? "This device has no Bluetooth adapter." : "Press Start mouse mode, then pair with your computer.");
    }





    private void stop() {
        requestedStart = false;
        if (screen != null) screen.pauseAim();
        mouse.stop();
        showStatus("Mouse mode stopped.");
    }





    private void showStatus(String message) {
        if (screen != null) screen.showStatus(message);
    }





    private boolean permission() {
        return Build.VERSION.SDK_INT < 31 ||
            (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED &&
             checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }





    private void start() {
        if (adapter == null) { showStatus("Bluetooth is unavailable."); return; }
        if (!permission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},10);
            return;
        }
        if (!adapter.isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),11);
            return;
        }
        requestedStart = true;
        mouse.start();
    }





    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if (request == 10) {
            if (permission()) start(); else showStatus("Nearby devices permission is required.");
        }
    }





    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request == 11) {
            if (result == RESULT_OK) start();
            else showStatus("Bluetooth must be enabled. Retry when ready.");
        }
        if (request == 12) {
            if (result > 0) {
                mouse.allowPairing(true);
                showStatus("Discoverable as " + adapter.getName() + ". Pair from the receiving device.");
                new android.os.Handler(getMainLooper()).postDelayed(() -> {
                    mouse.allowPairing(false);
                    if (!mouse.connected() && mouse.ready()) showStatus("Pairing window ended. Select a paired device or retry.");
                }, result*1000L);
            } else {
                mouse.allowPairing(false);
                if (!mouse.connected()) showStatus("Discoverability not enabled.");
            }
        }
    }





    private void discover() {
        if (!mouse.ready()) return;
        mouse.allowPairing(true);
        Intent intent=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
        try { startActivityForResult(intent,12); }
        catch(RuntimeException e) { mouse.allowPairing(false); showStatus("Could not open Bluetooth discoverability."); }
    }





    private void chooseDevice() {
        if (!mouse.ready()) return;
        List<BluetoothDevice> devices=mouse.paired();
        if (devices.isEmpty()) { showStatus("No paired devices. Use Make discoverable first."); return; }
        String[] names=new String[devices.size()];
        for (int i = 0;i < devices.size();i++) {
            BluetoothDevice d=devices.get(i);
            names[i]=(d.getName() == null?"Bluetooth device":d.getName())+" ("+d.getAddress()+")";
        }
        new AlertDialog.Builder(this).setTitle("Connect to a paired device")
            .setItems(names,(dialog,i)->mouse.connect(devices.get(i)))
            .setNegativeButton("Cancel",null).show();
    }





    @Override protected void onResume() {
        super.onResume();
        if (screen != null) screen.resumeSensors();
        if (requestedStart && permission() && adapter != null && adapter.isEnabled() && !mouse.ready()) mouse.start();
    }





    @Override protected void onStop() {
        super.onStop();
        if (screen != null) screen.suspendSensors();
        if (mouse != null) mouse.release();
    }





    @Override public void onBackPressed() {
        if (screen == null || !screen.back()) super.onBackPressed();
    }





    @Override protected void onDestroy() {
        if (screen != null) screen.close();
        if (mouse != null) mouse.close();
        super.onDestroy();
    }
}
