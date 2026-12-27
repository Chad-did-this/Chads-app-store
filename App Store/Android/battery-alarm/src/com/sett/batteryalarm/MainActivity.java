package com.sett.batteryalarm;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public class MainActivity extends Activity {
    int bg=0xff10141b, panel=0xff1b222c, ink=0xffeef4f8, muted=0xffa4b2bf, mint=0xff74dcc5, red=0xffff998e;
    SharedPreferences prefs;
    LinearLayout root;
    TextView temperature, details, status, hotLabel, coolLabel;
    SeekBar hotSeek,coolSeek;
    Button toggle,silence;
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable refresh=new Runnable(){public void run(){refresh();handler.postDelayed(this,1000);}};
    int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    TextView label(String s,int size,int c,boolean bold) {TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    LinearLayout stack(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    void gap(LinearLayout x,int n){Space s=new Space(this);x.addView(s,new LinearLayout.LayoutParams(1,dp(n)));}
    LinearLayout card(){LinearLayout v=stack();v.setBackground(shape(panel,22));v.setPadding(dp(20),dp(18),dp(20),dp(18));root.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
    Button button(String s,int c,int text,View.OnClickListener listener){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(16);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(text);b.setBackground(shape(c,14));b.setMinHeight(dp(50));b.setOnClickListener(listener);return b;}
    public void onCreate(Bundle b) {
        super.onCreate(b);prefs=getSharedPreferences(MonitorService.PREF,MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=stack();root.setPadding(dp(20),dp(24),dp(20),dp(28));root.setBackgroundColor(bg);scroll.addView(root);setContentView(scroll);
        root.addView(label("Battery Alarm",28,ink,true));gap(root,5);
        root.addView(label("Charge fast. Know when to unplug.",15,muted,false));gap(root,22);
        LinearLayout reading=card();
        reading.addView(label("BATTERY TEMPERATURE",12,muted,true));gap(reading,6);
        temperature=label("--.-°C",56,mint,true);reading.addView(temperature);
        details=label("Waiting for sensor",15,muted,false);reading.addView(details);gap(reading,12);
        status=label("Monitoring off",16,muted,true);reading.addView(status);
        gap(root,14);
        toggle=button("Start monitoring",mint,bg,v->{if(MonitorService.running){stopService(new Intent(this,MonitorService.class));prefs.edit().putBoolean("cooling",false).apply();}else requestStart(MonitorService.START);handler.postDelayed(()->refresh(),250);});root.addView(toggle,new LinearLayout.LayoutParams(-1,dp(54)));
        gap(root,8);silence=button("Silence alarm",panel,ink,v->{if(MonitorService.running)startService(new Intent(this,MonitorService.class).setAction(MonitorService.SILENCE));});root.addView(silence,new LinearLayout.LayoutParams(-1,dp(50)));
        gap(root,18);
        LinearLayout setting=card();setting.addView(label("Temperature limits",20,ink,true));gap(setting,14);
        hotLabel=label("",18,red,true);setting.addView(hotLabel);
        setting.addView(label("Ring at or above this battery temperature.",13,muted,false));
        hotSeek=new SeekBar(this);hotSeek.setMax(15);hotSeek.setProgress(prefs.getInt("hot",40)-35);setting.addView(hotSeek);
        gap(setting,14);coolLabel=label("",18,mint,true);setting.addView(coolLabel);
        setting.addView(label("Ring again when the battery cools to this value.",13,muted,false));
        coolSeek=new SeekBar(this);coolSeek.setMax(prefs.getInt("hot",40)-21);coolSeek.setProgress(prefs.getInt("cool",32)-20);setting.addView(coolSeek);
        hotSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar v,int progress,boolean user){int hot=35+progress;int cool=Math.min(prefs.getInt("cool",32),hot-1);prefs.edit().putInt("hot",hot).putInt("cool",cool).apply();coolSeek.setMax(hot-21);coolSeek.setProgress(cool-20);limits();}public void onStartTrackingTouch(SeekBar v){}public void onStopTrackingTouch(SeekBar v){}});
        coolSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar v,int progress,boolean user){prefs.edit().putInt("cool",20+progress).apply();limits();}public void onStartTrackingTouch(SeekBar v){}public void onStopTrackingTouch(SeekBar v){}});
        limits();gap(setting,10);
        Switch charging=new Switch(this);charging.setText("Warn only while plugged in");charging.setTextColor(ink);charging.setChecked(prefs.getBoolean("chargingOnly",true));charging.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("chargingOnly",on).apply());setting.addView(charging);gap(setting,10);
        Switch cool=new Switch(this);cool.setText("Ring when cooled");cool.setTextColor(ink);cool.setChecked(prefs.getBoolean("coolAlert",true));cool.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("coolAlert",on).apply());setting.addView(cool);
        gap(root,16);root.addView(button("Start / test alarm (5 sec)",panel,ink,v->requestStart(MonitorService.TEST)),new LinearLayout.LayoutParams(-1,dp(52)));
        gap(root,8);root.addView(button("Open battery optimization settings",panel,ink,v->{try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}catch(Exception e){Toast.makeText(this,"Open Settings → Apps → Battery Alarm → Battery.",Toast.LENGTH_LONG).show();}}),new LinearLayout.LayoutParams(-1,dp(54)));
        gap(root,12);root.addView(label("Keep monitoring enabled and allow notifications. Set Battery Alarm to Unrestricted in Android battery settings if available. Check your alarm volume. This app alerts you; it cannot stop charging.",13,muted,false));
    }
    void limits(){hotLabel.setText("Hot alarm   "+prefs.getInt("hot",40)+"°C");coolLabel.setText("Cool alarm   "+prefs.getInt("cool",32)+"°C");}
    void requestStart(String action){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){pending=action;requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);}
        else launch(action);
    }
    String pending=MonitorService.START;
    public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==1){if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED){launch(pending);}else{Toast.makeText(this,"Allow notifications to monitor reliably.",Toast.LENGTH_LONG).show();}}}
    void launch(String action){try{startForegroundService(new Intent(this,MonitorService.class).setAction(action));}catch(Exception e){Toast.makeText(this,"Could not start monitoring: "+e.getMessage(),Toast.LENGTH_LONG).show();}}
    void refresh(){
        Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(i!=null){int t=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);int l=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);boolean plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        temperature.setText(t==Integer.MIN_VALUE?"--.-°C":String.format(Locale.US,"%.1f°C",t/10f));temperature.setTextColor(t>=prefs.getInt("hot",40)*10?red:mint);
        details.setText((l<0?"--":l+"%")+" battery  •  "+(plugged?"Plugged in":"Unplugged"));}
        boolean running=MonitorService.running;
        status.setText(!running?"Monitoring off":!MonitorService.alarm.isEmpty()?MonitorService.alarm:MonitorService.cooling?"Waiting for battery to cool":"Monitoring on");
        status.setTextColor(!running?muted:!MonitorService.alarm.isEmpty()?red:mint);
        toggle.setText(running?"Stop monitoring":"Start monitoring");
        silence.setVisibility(MonitorService.alarm.isEmpty()?View.GONE:View.VISIBLE);
    }
    public void onResume(){super.onResume();handler.post(refresh);}
    public void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
