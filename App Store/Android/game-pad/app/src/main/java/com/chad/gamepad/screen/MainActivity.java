package com.chad.gamepad.screen;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import com.chad.gamepad.connection.BluetoothGamePad;
import com.chad.gamepad.controls.Bindings;
import com.chad.gamepad.layout.HudLayout;
import com.chad.gamepad.layout.HudLayout.Bubble;

public final class MainActivity extends Activity implements GameHud.Editor {
    private BluetoothAdapter adapter;
    private BluetoothGamePad pad;
    private HudLayout layout;
    private GameHud hud;
    private TextView status;
    private String message="Start Bluetooth to connect.";
    private boolean started,editing,keyboardOnly;
    private final Set<Integer> testKeys=new HashSet<>();
    private static final int BG=0xff101318;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        BluetoothManager manager=getSystemService(BluetoothManager.class);
        adapter=manager==null?null:manager.getAdapter();
        layout=new HudLayout(this);
        pad=new BluetoothGamePad(this,adapter,this::showStatus);
        pad.setReportRate(layout.rate);
        home();
    }

    private int dp(float value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView label(String value,int size) {TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setPadding(dp(8),dp(5),dp(8),dp(5));return t;}
    private Button button(String value,Runnable action) {Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setOnClickListener(v->action.run());return b;}
    private LinearLayout column() {LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setBackgroundColor(BG);l.setPadding(dp(10),dp(10),dp(10),dp(10));return l;}
    private void fullscreen(boolean value) {
        getWindow().getDecorView().setSystemUiVisibility(value?5894:0);
    }

    private void home() {
        if(hud!=null) hud.cancel();hud=null;editing=false;fullscreen(false);
        testKeys.clear();pad.release();
        ScrollView scroll=new ScrollView(this);LinearLayout page=column();scroll.addView(page);
        page.addView(label("Game Pad",24));status=label(message,14);page.addView(status);
        LinearLayout row=new LinearLayout(this);
        row.addView(button("Start Bluetooth",this::start));row.addView(button("Make discoverable",this::discover));
        row.addView(button("Paired devices",this::chooseDevice));page.addView(row);
        LinearLayout play=new LinearLayout(this);
        play.addView(button("Play",()->showHud(false)));play.addView(button("Edit layout",()->showHud(true)));
        play.addView(button("Settings",this::settings));play.addView(button("Disconnect",()->{pad.disconnect();}));page.addView(play);
        page.addView(label("If the PC was paired using the Bluetooth Mouse app, remove that pairing and pair Game Pad again so the PC reads the keyboard/mouse descriptor.",12));
        CheckBox keyboardMode=new CheckBox(this);
        keyboardMode.setText("Keyboard only (test without mouse reports)");
        keyboardMode.setChecked(keyboardOnly);
        keyboardMode.setOnCheckedChangeListener((view,checked)->{
            keyboardOnly=checked;started=false;pad.setKeyboardOnly(checked);
            showStatus("Mode changed. Forget the phone on your PC, then Start Bluetooth and pair again.");
        });
        page.addView(keyboardMode);
        page.addView(button("Test keyboard keys",this::keyboardTest));
        page.addView(label("Left stick: movement   •   Right pad: look   •   Aim / Shoot: mouse buttons",13));
        setContentView(scroll);
    }

    private void keyboardTest() {
        if(hud!=null) hud.cancel();
        status=null;
        LinearLayout page=column();
        page.addView(label("Keyboard test",22));
        page.addView(label("Open Notepad on your computer. Press these buttons. They must type letters, not scroll.",14));
        LinearLayout row=new LinearLayout(this);
        String[] names={"W","A","S","D","R","Space"};
        for(String name:names) {
            int key=Bindings.OPTIONS.get(name);
            Button b=new Button(this);b.setText(name);b.setAllCaps(false);
            b.setOnTouchListener((v,event)->{
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN) {testKeys.add(key);b.setPressed(true);}
                else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL) {testKeys.remove(key);b.setPressed(false);}
                else return true;
                pad.state(testKeys,0);
                return true;
            });
            row.addView(b,new LinearLayout.LayoutParams(0,dp(64),1));
        }
        page.addView(row);
        page.addView(button("Back",this::home));setContentView(page);
    }

    private void showHud(boolean edit) {
        if(hud!=null) hud.cancel();
        editing=edit;status=null;fullscreen(true);
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(BG);
        hud=new GameHud(this,layout,pad,edit,this);
        frame.addView(hud,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER);
        top.addView(button(edit?"Done":"Menu",this::home));
        if(edit) {
            top.addView(button("+ Bubble",()->bubble(null)));
            top.addView(button("Reset",()->new AlertDialog.Builder(this).setMessage("Restore the default layout?")
                .setPositiveButton("Reset",(d,w)->{layout.reset();layout.save();hud.invalidate();}).setNegativeButton("Cancel",null).show()));
        }
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        frame.addView(top,p);setContentView(frame);
        if(edit) Toast.makeText(this,"Drag to move. Tap to change a binding or size.",Toast.LENGTH_SHORT).show();
    }

    private Spinner spinner(LinearLayout box,String title,List<String> names,String selected) {
        box.addView(label(title,13));Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
        s.setSelection(Math.max(0,names.indexOf(selected)));box.addView(s);return s;
    }
    private String name(int code) {
        for(Map.Entry<String,Integer> entry:Bindings.OPTIONS.entrySet()) if(entry.getValue()==code) return entry.getKey();
        return "A";
    }
    private SeekBar slider(LinearLayout box,String title,int maximum,int value) {
        box.addView(label(title,13));SeekBar bar=new SeekBar(this);bar.setMax(maximum);bar.setProgress(value);box.addView(bar);return bar;
    }

    @Override public void bubble(Bubble existing) {
        if(existing==null&&layout.bubbles.size()>=40) {Toast.makeText(this,"Maximum 40 bubbles",Toast.LENGTH_SHORT).show();return;}
        Bubble b=existing==null?new Bubble("Button",44,.5f,.5f,.08f,false):existing;
        LinearLayout box=column();EditText title=new EditText(this);title.setSingleLine(true);title.setText(b.label);box.addView(title);
        Spinner bind=spinner(box,"Key or mouse action",new ArrayList<>(Bindings.OPTIONS.keySet()),name(b.key));
        SeekBar size=slider(box,"Bubble size",145,Math.round(b.radius*1000)-45);
        CheckBox toggle=new CheckBox(this);toggle.setText("Toggle (tap again to release)");toggle.setChecked(b.toggle);box.addView(toggle);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(existing==null?"Add bubble":"Edit bubble").setView(box)
            .setPositiveButton("Save",(d,w)->{
                b.label=title.getText().toString().trim();if(b.label.isEmpty())b.label="Button";
                b.key=Bindings.OPTIONS.get(bind.getSelectedItem().toString());b.radius=(45+size.getProgress())/1000f;
                b.toggle=toggle.isChecked()&&b.key!=Bindings.UP_SCROLL&&b.key!=Bindings.DOWN_SCROLL;
                if(existing==null)layout.bubbles.add(b);layout.save();if(hud!=null)hud.invalidate();
            }).setNegativeButton("Cancel",null);
        if(existing!=null)dialog.setNeutralButton("Delete",(d,w)->{layout.bubbles.remove(b);layout.save();if(hud!=null)hud.invalidate();});
        dialog.show();
    }

    @Override public void stick() {
        LinearLayout box=column();List<String> names=new ArrayList<>();
        for(Map.Entry<String,Integer> e:Bindings.OPTIONS.entrySet())if(e.getValue()<1000)names.add(e.getKey());
        Spinner[] keys=new Spinner[4];String[] directions={"Up","Left","Down","Right"};
        for(int i=0;i<4;i++)keys[i]=spinner(box,directions[i],names,name(layout.movement[i]));
        SeekBar size=slider(box,"Stick size",250,Math.round(layout.stickRadius*1000)-100);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("Movement stick").setView(scroll).setPositiveButton("Save",(d,w)->{
            for(int i=0;i<4;i++)layout.movement[i]=Bindings.OPTIONS.get(keys[i].getSelectedItem().toString());
            layout.stickRadius=(100+size.getProgress())/1000f;layout.save();if(hud!=null)hud.invalidate();
        }).setNegativeButton("Cancel",null).show();
    }

    @Override public void look() {
        LinearLayout box=column();SeekBar size=slider(box,"Look pad size",350,Math.round(layout.lookRadius*1000)-100);
        new AlertDialog.Builder(this).setTitle("Look pad").setView(box).setPositiveButton("Save",(d,w)->{
            layout.lookRadius=(100+size.getProgress())/1000f;layout.save();if(hud!=null)hud.invalidate();
        }).setNegativeButton("Cancel",null).show();
    }

    private void settings() {
        LinearLayout box=column();
        SeekBar sensitivity=slider(box,"Mouse sensitivity",48,Math.round(layout.sensitivity*10)-2);
        SeekBar dead=slider(box,"Movement dead zone",40,Math.round(layout.deadZone*100)-10);
        List<String> rates=Arrays.asList("60","90","120","140","160","180","200","220","240");
        Spinner rate=spinner(box,"Report rate (Hz)",rates,String.valueOf(layout.rate));
        new AlertDialog.Builder(this).setTitle("Settings").setView(box).setPositiveButton("Save",(d,w)->{
            layout.sensitivity=(2+sensitivity.getProgress())/10f;layout.deadZone=(10+dead.getProgress())/100f;
            layout.rate=Integer.parseInt(rate.getSelectedItem().toString());pad.setReportRate(layout.rate);layout.save();
        }).setNegativeButton("Cancel",null).show();
    }

    private void showStatus(String value) {
        message=value;if(status!=null)status.setText(value);
        if(!padConnected()&&hud!=null)hud.cancel();
    }
    private boolean padConnected() {return pad!=null&&pad.connected();}

    private boolean permission() {
        return Build.VERSION.SDK_INT<31||(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
            &&checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    private void start() {
        if(adapter==null){showStatus("No Bluetooth adapter.");return;}
        if(!permission()){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},10);return;}
        if(!adapter.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),11);return;}
        started=true;pad.start();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(request==10){if(permission())start();else showStatus("Nearby devices permission required.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==11&&result==RESULT_OK)start();
        if(request==12){
            pad.allowPairing(result>0);
            if(result>0){showStatus("Pair Game Pad from your computer.");new Handler(getMainLooper()).postDelayed(()->pad.allowPairing(false),result*1000L);}
        }
    }
    private void discover() {
        if(!pad.ready()){showStatus("Start Bluetooth first.");return;}
        pad.allowPairing(true);
        Intent intent=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
        try{startActivityForResult(intent,12);}catch(RuntimeException e){pad.allowPairing(false);showStatus("Discoverability unavailable.");}
    }
    private void chooseDevice() {
        if(!pad.ready()){showStatus("Start Bluetooth first.");return;}
        List<BluetoothDevice> devices=pad.paired();
        if(devices.isEmpty()){showStatus("Make discoverable and pair from your computer first.");return;}
        String[] names=new String[devices.size()];
        for(int i=0;i<devices.size();i++){BluetoothDevice d=devices.get(i);names[i]=(d.getName()==null?"Bluetooth device":d.getName())+" ("+d.getAddress()+")";}
        new AlertDialog.Builder(this).setTitle("Connect to computer").setItems(names,(d,i)->pad.connect(devices.get(i))).setNegativeButton("Cancel",null).show();
    }
    @Override public void onBackPressed(){if(hud!=null)home();else super.onBackPressed();}
    @Override protected void onResume(){super.onResume();if(started&&permission()&&adapter!=null&&adapter.isEnabled()&&!pad.ready())pad.start();}
    @Override protected void onPause(){testKeys.clear();if(hud!=null)hud.cancel();if(pad!=null)pad.release();super.onPause();}
    @Override protected void onDestroy(){if(pad!=null)pad.close();super.onDestroy();}
}
