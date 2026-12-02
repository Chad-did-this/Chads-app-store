package com.chad.phoneserver.background;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import com.chad.phoneserver.files.SiteFolder;
import com.chad.phoneserver.network.*;
import com.chad.phoneserver.data.LocalDataStore;
import com.chad.phoneserver.ui.MainActivity;
import java.util.*;
import java.util.concurrent.*;

public final class ServerService extends Service {
    public static final String START="com.chad.phoneserver.START",STOP="com.chad.phoneserver.STOP",STOP_ALL="com.chad.phoneserver.STOP_ALL";
    public static final String[] MODES={"web","files","api","data"};
    private static final String CHANNEL="phone_server";
    public static final Map<String,Slot> slots=new ConcurrentHashMap<>();
    static { for(String mode:MODES) slots.put(mode,new Slot()); }

    public static final class Slot {
        public volatile String status="Stopped",url="",secret="";
        public volatile HttpServer server;
        public long generation;
        public boolean busy() { return status.equals("Running")||status.equals("Starting"); }
    }

    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LocalDataStore data;
    private boolean destroyed,foreground;

    @Override public void onCreate() {
        super.onCreate();
        data=new LocalDataStore(this);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Phone Server",NotificationManager.IMPORTANCE_LOW));
        handler.postDelayed(check,2000);
    }

    private Notification notice() {
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),flags);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,ServerService.class).setAction(STOP_ALL),flags);
        int count=0; for(Slot slot:slots.values()) if(slot.busy()) count++;
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("Phone Server").setContentText(count+" active or starting services").setOngoing(true).setContentIntent(open).addAction(new Notification.Action.Builder(null,"Stop all",stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null||STOP_ALL.equals(intent.getAction())) { stopAll(); return START_NOT_STICKY; }
        String mode=intent.getStringExtra("mode");
        Slot slot=mode==null?null:slots.get(mode);
        if(slot==null) { if(!foreground) stopSelf(); return START_NOT_STICKY; }
        if(STOP.equals(intent.getAction())) { stopSlot(slot); updateNotice(); return START_NOT_STICKY; }
        if(!START.equals(intent.getAction())||slot.busy()) return START_NOT_STICKY;
        slot.status="Starting";
        long generation=++slot.generation;
        String host=intent.getStringExtra("host"),folder=intent.getStringExtra("folder"),secret=intent.getStringExtra("secret");
        int port=intent.getIntExtra("port",8080);
        if(!foreground) {
            if(Build.VERSION.SDK_INT>=34) startForeground(21,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(21,notice());
            foreground=true;
        } else updateNotice();

        worker.execute(()-> {
            try {
                boolean api=mode.equals("api")||mode.equals("data");
                SiteFolder site=api?null:new SiteFolder(this,folder);
                if(mode.equals("files")&&!site.hasFolder()) throw new IllegalArgumentException("Select a file folder first");
                HttpServer candidate=new HttpServer(site,host,port,secret==null?"":secret,mode,api?new ApiRoutes(mode,data):null);
                handler.post(()-> {
                    if(destroyed||slot.generation!=generation) { candidate.close(); return; }
                    slot.server=candidate; slot.url="http://"+host+":"+port+"/"; slot.secret=secret==null?"":secret; slot.status="Running";
                    candidate.start(); updateNotice();
                });
            } catch(Exception e) {
                handler.post(()-> {
                    if(destroyed||slot.generation!=generation) return;
                    slot.status="Error: "+e.getClass().getSimpleName()+(e.getMessage()==null?"":": "+e.getMessage());
                    updateNotice();
                });
            }
        });
        return START_NOT_STICKY;
    }

    private void stopSlot(Slot slot) {
        slot.generation++;
        HttpServer old=slot.server; slot.server=null;
        if(old!=null) old.close();
        slot.status="Stopped"; slot.url=""; slot.secret="";
    }

    private void stopAll() {
        for(Slot slot:slots.values()) stopSlot(slot);
        stopSelf();
    }

    private void updateNotice() {
        if(destroyed) return;
        for(Slot slot:slots.values()) if(slot.busy()) {
            getSystemService(NotificationManager.class).notify(21,notice()); return;
        }
        stopSelf();
    }

    private final Runnable check=new Runnable() {
        public void run() {
            if(destroyed) return;
            boolean changed=false;
            for(Slot slot:slots.values()) if(slot.server!=null&&!slot.server.isOpen()) {
                stopSlot(slot); slot.status="Error: socket closed"; changed=true;
            }
            if(changed) updateNotice();
            handler.postDelayed(this,2000);
        }
    };

    @Override public void onDestroy() {
        destroyed=true; handler.removeCallbacks(check);
        for(Slot slot:slots.values()) if(slot.busy()) stopSlot(slot);
        worker.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
