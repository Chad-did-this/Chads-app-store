package com.chad.phoneserver.background;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import com.chad.phoneserver.files.SiteFolder;
import com.chad.phoneserver.network.HttpServer;
import com.chad.phoneserver.ui.MainActivity;
import java.util.concurrent.*;

public final class ServerService extends Service {
    public static final String START="com.chad.phoneserver.START", STOP="com.chad.phoneserver.STOP";
    private static final String CHANNEL="phone_server";
    public static volatile String status="Stopped", url="", password="";
    public static volatile HttpServer server;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private volatile boolean destroyed;
    private boolean starting;

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Phone Server",NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification notice(String message) {
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),flags);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,ServerService.class).setAction(STOP),flags);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("Phone Server").setContentText(message).setOngoing(true).setContentIntent(open).addAction(new Notification.Action.Builder(null,"Stop server",stop).build()).build();
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null || STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if(!START.equals(intent.getAction()) || starting || server!=null) return START_NOT_STICKY;
        starting=true;
        status="Starting";
        String host=intent.getStringExtra("host"), folder=intent.getStringExtra("folder"), secret=intent.getStringExtra("password");
        int port=intent.getIntExtra("port",8080);
        Notification notification=notice("Starting local server");
        if(Build.VERSION.SDK_INT>=34) startForeground(21,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(21,notification);
        worker.execute(() -> {
            try {
                SiteFolder site=new SiteFolder(this,folder);
                HttpServer candidate=new HttpServer(site,host,port,secret==null?"":secret);
                handler.post(() -> {
                    if(destroyed) { candidate.close(); return; }
                    starting=false;
                    server=candidate;
                    url="http://"+host+":"+port+"/";
                    password=secret==null?"":secret;
                    status="Running";
                    candidate.start();
                    getSystemService(NotificationManager.class).notify(21,notice(url));
                    handler.postDelayed(check,2000);
                });
            } catch(Exception e) {
                handler.post(() -> {
                    if(destroyed) return;
                    status="Error: "+e.getClass().getSimpleName()+(e.getMessage()==null?"":": "+e.getMessage());
                    starting=false;
                    stopSelf();
                });
            }
        });
        return START_NOT_STICKY;
    }

    private final Runnable check=new Runnable() {
        public void run() {
            if(destroyed) return;
            if(server!=null && !server.isOpen()) { status="Error: server socket closed"; stopSelf(); return; }
            handler.postDelayed(this,2000);
        }
    };

    @Override public void onDestroy() {
        destroyed=true;
        handler.removeCallbacks(check);
        HttpServer old=server;
        server=null;
        if(old!=null) old.close();
        worker.shutdownNow();
        if(!status.startsWith("Error:")) status="Stopped";
        url="";
        password="";
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
