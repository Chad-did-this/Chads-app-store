package com.sett.batteryalarm;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.Locale;

public class MonitorService extends Service {
    static final String PREF="settings", START="start", STOP="stop", SILENCE="silence", TEST="test";
    static final String CHANNEL="monitor";
    static volatile boolean running=false;
    static volatile String alarm="";
    static volatile boolean cooling=false;
    final AlarmLogic logic=new AlarmLogic();
    private Handler handler;
    private Ringtone ringtone;
    private Vibrator vibrator;
    private boolean registered;
    private int temp=Integer.MIN_VALUE, level=-1;
    private boolean plugged;
    private SharedPreferences prefs;
    private final BroadcastReceiver receiver=new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { read(i); }
    };
    private final Runnable poll=new Runnable() {
        public void run() {
            read(registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
            handler.postDelayed(this,15000);
        }
    };
    public void onCreate() {
        super.onCreate();
        prefs=getSharedPreferences(PREF,MODE_PRIVATE);
        handler=new Handler(Looper.getMainLooper());
        vibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Battery monitoring",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        logic.cooling=prefs.getBoolean("cooling",false);
        cooling=logic.cooling;
    }
    public int onStartCommand(Intent i,int flags,int id) {
        String action=i==null?START:i.getAction();
        if(STOP.equals(action)) { prefs.edit().putBoolean("cooling",false).apply(); stopSelf(); return START_NOT_STICKY; }
        running=true;
        startForeground(1,notification());
        if(SILENCE.equals(action)) silence();
        if(!registered) {
            registered=true;
            registerReceiver(receiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            handler.removeCallbacks(poll);
            handler.post(poll);
        }
        if(TEST.equals(action) && alarm.isEmpty()) {
            ring("Test alarm");
            handler.postDelayed(()->{if("Test alarm".equals(alarm))silence();},5000);
        }
        return START_STICKY;
    }
    void read(Intent i) {
        if(i==null)return;
        temp=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        boolean wasPlugged=plugged;
        plugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        if(wasPlugged && !plugged && "Unplug charger".equals(alarm)) silence();
        AlarmLogic.Event event=logic.update(temp,plugged,prefs.getBoolean("chargingOnly",true),prefs.getInt("hot",40),prefs.getInt("cool",32));
        if(event!=AlarmLogic.Event.NONE) {
            cooling=logic.cooling;
            prefs.edit().putBoolean("cooling",cooling).apply();
            if(event==AlarmLogic.Event.HOT) ring(plugged?"Unplug charger":"Battery too hot");
            else if(prefs.getBoolean("coolAlert",true)) ring("Battery cooled");
            else silence();
        }
        updateNotification();
    }
    void ring(String reason) {
        silence();
        alarm=reason;
        try {
            ringtone=RingtoneManager.getRingtone(this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            if(ringtone==null) ringtone=RingtoneManager.getRingtone(this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            if(ringtone!=null) {
                ringtone.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                if(Build.VERSION.SDK_INT>=28)ringtone.setLooping(true);
                ringtone.play();
            }
        } catch(Exception ignored) {}
        try { if(vibrator!=null && vibrator.hasVibrator())vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,500,500,1200},0)); } catch(Exception ignored) {}
        updateNotification();
    }
    void silence() {
        if(ringtone!=null) {ringtone.stop();ringtone=null;}
        if(vibrator!=null)vibrator.cancel();
        alarm="";
        updateNotification();
    }
    PendingIntent command(String s,int request) {
        return PendingIntent.getService(this,request,new Intent(this,MonitorService.class).setAction(s),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    Notification notification() {
        String value=temp==Integer.MIN_VALUE?"Waiting for battery reading":String.format(Locale.US,"%.1f°C • %s • %s",temp/10f,level<0?"--":level+"%",plugged?"Plugged in":"Unplugged");
        String title=alarm.isEmpty()?(logic.cooling?"Cooling down":"Battery Alarm • Monitoring"):alarm;
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_battery).setContentTitle(title).setContentText(value).setOnlyAlertOnce(true).setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(new Notification.Action.Builder(null,"Silence",command(SILENCE,2)).build())
        .addAction(new Notification.Action.Builder(null,"Stop monitoring",command(STOP,3)).build());
        return b.build();
    }
    void updateNotification() { if(running)getSystemService(NotificationManager.class).notify(1,notification()); }
    public void onDestroy() {
        running=false; silence(); cooling=false;
        if(registered)unregisterReceiver(receiver);
        handler.removeCallbacksAndMessages(null);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    public IBinder onBind(Intent i){return null;}
}
