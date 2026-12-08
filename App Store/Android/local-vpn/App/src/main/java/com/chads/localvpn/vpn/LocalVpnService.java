package com.chads.localvpn.vpn;

import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.*;
import com.chads.localvpn.dns.*;
import com.chads.localvpn.ui.MainActivity;
import java.io.*;
import java.util.concurrent.*;
import java.util.Set;

public final class LocalVpnService extends VpnService {
    private Session session;
    private FullTunnel full;
    private final android.os.Handler monitor=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable checkFull=new Runnable(){public void run(){
        if(full==null)return;
        if(!full.running()){ActivityLog.add("ERROR","Packet engine stopped");stopVpn();return;}
        ActivityLog.sentBytes=full.sent();ActivityLog.receivedBytes=full.received();
        monitor.postDelayed(this,1000);
    }};
    private static final class Session {
        volatile boolean active = true;
        ParcelFileDescriptor tun;
        Thread reader;
        ThreadPoolExecutor workers = new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(128),new ThreadPoolExecutor.AbortPolicy());
        void close() { active=false; workers.shutdownNow(); if(tun!=null) try {tun.close();}catch(IOException ignored){} if(reader!=null) reader.interrupt(); }
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent == null || "stop".equals(intent.getAction())) { stopVpn(); return START_NOT_STICKY; }
        if (session != null || full != null) return START_NOT_STICKY;
        startForeground(1,notification());
        Session s = new Session(); session=s;
        try {
            Settings settings = new Settings(this);
            if(settings.mode().equals("full")) {
                ActivityLog.sentBytes=0;ActivityLog.receivedBytes=0;full=new FullTunnel(this);full.start(settings);ActivityLog.status="Full traffic mode active";monitor.post(checkFull);return START_NOT_STICKY;
            }
            boolean firewall = settings.mode().equals("firewall");
            Builder builder = new Builder().setSession("Local VPN").setMtu(1500).setBlocking(true).addAddress("10.77.0.1",32);
            DnsResolver resolver = firewall ? null : new DnsResolver(this,settings.resolver());
            DomainRules rules = new DomainRules(settings.domains());
            if (firewall) {
                Set<String> apps = settings.apps(); int included=0;
                for(String app:apps) if(!app.equals(getPackageName())) {
                    try {builder.addAllowedApplication(app); included++;}catch(PackageManager.NameNotFoundException ignored){}
                }
                if(included==0) throw new IOException("Select at least one installed app");
                builder.addRoute("0.0.0.0",0).addAddress("fd77::1",128).addRoute("::",0).addDnsServer("10.77.0.2");
            } else {
                builder.addRoute("10.77.0.2",32).addDnsServer("10.77.0.2").allowFamily(android.system.OsConstants.AF_INET6).addDisallowedApplication(getPackageName());
            }
            s.tun=builder.establish(); if(s.tun==null) throw new IOException("VPN permission not available");
            ActivityLog.status=firewall?"App firewall active":"DNS filter active";
            s.reader=new Thread(()->read(s,firewall,rules,resolver),"vpn-reader"); s.reader.start();
        }catch(Exception | LinkageError e){ ActivityLog.add("ERROR",String.valueOf(e.getMessage())); stopVpn(); }
        return START_NOT_STICKY;
    }
    private void read(Session s,boolean firewall,DomainRules rules,DnsResolver resolver) {
        try {
            FileInputStream input=new FileInputStream(s.tun.getFileDescriptor());
            FileOutputStream output=new FileOutputStream(s.tun.getFileDescriptor());
            byte[] buffer=new byte[32768];
            while(s.active) {
                int n=input.read(buffer); if(n<0) break; if(n==0) continue;
                if(firewall){ActivityLog.dropped.incrementAndGet();continue;}
                Ipv4DnsPacket packet=Ipv4DnsPacket.parse(buffer,n);
                if(packet==null){ActivityLog.dropped.incrementAndGet();continue;}
                try {s.workers.execute(()->handle(s,packet,rules,resolver,output));}
                catch(RejectedExecutionException e){ActivityLog.errors.incrementAndGet();}
            }
        }catch(IOException e){if(s.active) ActivityLog.add("ERROR","VPN interface: "+e.getMessage());}
        finally {if(s.active) new android.os.Handler(getMainLooper()).post(()->{if(session==s) stopVpn();});}
    }
    private void handle(Session s,Ipv4DnsPacket packet,DomainRules rules,DnsResolver resolver,FileOutputStream output) {
        if(!s.active)return;
        DnsMessage query=DnsMessage.parse(packet.payload); if(query==null){ActivityLog.errors.incrementAndGet();return;}
        byte[] response;
        if(rules.blocks(query.name)){response=query.failure(packet.payload,3);ActivityLog.blocked.incrementAndGet();ActivityLog.add("BLOCK",query.name);}
        else {try {response=resolver.resolve(packet.payload); if(response.length>1472 || (response[2]&2)!=0) throw new IOException("Large/truncated DNS response"); ActivityLog.allowed.incrementAndGet();ActivityLog.add("ALLOW",query.name);}
            catch(IOException e){response=query.failure(packet.payload,2);ActivityLog.errors.incrementAndGet();ActivityLog.add("DNS ERROR",query.name);}}
        synchronized(output){if(s.active)try{output.write(packet.response(response));}catch(IOException e){ActivityLog.errors.incrementAndGet();}}
    }
    private Notification notification(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("vpn","Local VPN",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,LocalVpnService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"vpn").setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("Local VPN").setContentText("Local network controls active").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Stop",stop).build()).build();
    }
    private void stopVpn(){monitor.removeCallbacks(checkFull);if(full!=null){try{full.close();}finally{full=null;}}Session s=session;session=null;if(s!=null)s.close();ActivityLog.status="Stopped";stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onRevoke(){stopVpn();super.onRevoke();}
    @Override public void onDestroy(){monitor.removeCallbacks(checkFull);if(full!=null){try{full.close();}finally{full=null;}}if(session!=null){session.close();session=null;}ActivityLog.status="Stopped";super.onDestroy();}
}
