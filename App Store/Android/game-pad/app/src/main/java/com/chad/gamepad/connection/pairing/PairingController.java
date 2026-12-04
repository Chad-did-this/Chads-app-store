package com.chad.gamepad.connection.pairing;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.*;
import java.util.function.Consumer;
import com.chad.gamepad.connection.BluetoothGamePad;

public final class PairingController {
    private final Activity activity;
    private final BluetoothAdapter adapter;
    private final BluetoothGamePad pad;
    private final Consumer<String> status;
    private boolean started;
    public PairingController(Activity activity,BluetoothAdapter adapter,BluetoothGamePad pad,Consumer<String> status) {
        this.activity=activity;this.adapter=adapter;this.pad=pad;this.status=status;
    }
    public void reset() {started=false;}
    public void restart() {started=false;pad.stop();start();}
    public void resume() {
        if(started&&permission()&&adapter!=null&&adapter.isEnabled()&&!pad.ready())pad.start();
    }

    public boolean permission() {
        return Build.VERSION.SDK_INT<31||(activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
            &&activity.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    public void start() {
        if(adapter==null){status.accept("No Bluetooth adapter.");return;}
        if(!permission()){activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},10);return;}
        if(!adapter.isEnabled()){activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),11);return;}
        started=true;pad.start();
    }
    public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        if(request==10){if(permission())start();else status.accept("Nearby devices permission required.");}
    }
    public void onActivityResult(int request,int result,Intent data) {
        if(request==11&&result==Activity.RESULT_OK)start();
        if(request==12){
            pad.allowPairing(result>0);
            if(result>0){status.accept("Pair Game Pad from your computer.");new Handler(activity.getMainLooper()).postDelayed(()->pad.allowPairing(false),result*1000L);}
        }
    }
    public void discover() {
        if(!pad.ready()){status.accept("Start Bluetooth first.");return;}
        pad.allowPairing(true);
        Intent intent=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
        try{activity.startActivityForResult(intent,12);}catch(RuntimeException e){pad.allowPairing(false);status.accept("Discoverability unavailable.");}
    }
    public void chooseDevice() {
        if(!pad.ready()){status.accept("Start Bluetooth first.");return;}
        List<BluetoothDevice> devices=pad.paired();
        if(devices.isEmpty()){status.accept("Make discoverable and pair from your computer first.");return;}
        String[] names=new String[devices.size()];
        for(int i=0;i<devices.size();i++){BluetoothDevice d=devices.get(i);names[i]=(d.getName()==null?"Bluetooth device":d.getName())+" ("+d.getAddress()+")";}
        new AlertDialog.Builder(activity).setTitle("Connect to computer").setItems(names,(d,i)->pad.connect(devices.get(i))).setNegativeButton("Cancel",null).show();
    }
}
