package com.sets.minikeyboard3;
import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.sets.minikeyboard3.overlay.FloatingService;

public class SetupActivity extends Activity {
    TextView status;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(28,40,28,28);
        l.setBackgroundColor(0xff1b1028);
        TextView title=new TextView(this); title.setText("Mini Keyboard 3.0"); title.setTextSize(28); title.setTextColor(0xffe0b0ff); l.addView(title);
        status=new TextView(this); l.addView(status); status.setTextColor(-1);
        add(l,"Allow display over other apps",()->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        add(l,"Start floating sword",()->{if(Settings.canDrawOverlays(this)){ startForegroundService(new Intent(this,FloatingService.class)); finish(); }else Toast.makeText(this,"Grant overlay permission first",Toast.LENGTH_SHORT).show();});
        add(l,"Stop floating sword",()->{getSharedPreferences("settings",0).edit().putBoolean("running",false).apply();stopService(new Intent(this,FloatingService.class));});
        add(l,"Enable Mini Keyboard input method",()->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        add(l,"Choose keyboard (Android)",()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        TextView t=new TextView(this); t.setText("Double tap: action bar\nHold: Modes\nHold and drag: move sword\nSingle and triple tap: no action\n\nUse the Android keyboard picker to switch keyboards."); t.setTextColor(0xffdfcde8); l.addView(t); setContentView(l);
    }
    void add(LinearLayout l,String text,Runnable r){Button b=new Button(this); b.setText(text); b.setAllCaps(false);b.setOnClickListener(v->r.run());l.addView(b);}
    @Override public void onResume(){super.onResume();status.setText(Settings.canDrawOverlays(this)?"Overlay permission granted":"Overlay permission required");}
}
