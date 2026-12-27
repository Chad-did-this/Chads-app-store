package com.sett.homeorganizer;

import android.content.*;
import android.net.nsd.*;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.JSONObject;

final class StatusServer {
    private final SharedPreferences prefs;
    private final NsdManager nsd;
    private volatile boolean running;
    private volatile String snapshot="{\"phase\":\"Idle\",\"message\":\"Waiting for a layout operation\"}";
    private ServerSocket listener;
    private NsdManager.RegistrationListener registration;
    StatusServer(Context c){
        prefs=c.getSharedPreferences(MainActivity.PREF,0);
        nsd=(NsdManager)c.getSystemService(Context.NSD_SERVICE);
    }
    static String pairingCode(SharedPreferences p){
        String code=p.getString("statusCode","");
        if(StatusWire.normalize(code).length()!=12){code=StatusWire.newCode();p.edit().putString("statusCode",code).apply();}
        return code;
    }
    void publish(String phase,String message,String journal,int moves,int removed,int pages,int scans){
        try{snapshot=new JSONObject().put("phase",phase).put("message",message).put("journal",journal)
           .put("moves",moves).put("removed",removed).put("pages",pages).put("scans",scans)
           .put("timestamp",System.currentTimeMillis()).toString();}catch(Exception ignored){}
    }
    synchronized void start(){
        if(running)return;
        final ServerSocket socket;
        try{socket=new ServerSocket();socket.setReuseAddress(true);socket.bind(new InetSocketAddress(StatusWire.PORT));}
        catch(IOException e){android.util.Log.w("OrganizerStatus","Status socket unavailable",e);return;}
        listener=socket;running=true;
        if(nsd!=null){
            NsdServiceInfo info=new NsdServiceInfo();info.setServiceName("Home Organizer "+Build.MODEL);
            info.setServiceType(StatusWire.TYPE);info.setPort(StatusWire.PORT);
            registration=new NsdManager.RegistrationListener(){
                public void onServiceRegistered(NsdServiceInfo i){}
                public void onRegistrationFailed(NsdServiceInfo i,int error){android.util.Log.w("OrganizerStatus","Discovery registration failed: "+error);}
                public void onServiceUnregistered(NsdServiceInfo i){}
                public void onUnregistrationFailed(NsdServiceInfo i,int error){}
            };
            try{nsd.registerService(info,NsdManager.PROTOCOL_DNS_SD,registration);}catch(Exception e){android.util.Log.w("OrganizerStatus","Discovery unavailable",e);}
        }
        Thread thread=new Thread(()->serve(socket),"organizer-local-status");thread.setDaemon(true);thread.start();
    }
    private boolean local(InetAddress a){
        if(a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress())return true;
        byte[] b=a.getAddress();return b.length==16&&(b[0]&0xfe)==0xfc;
    }
    private void serve(ServerSocket socket){
        while(!socket.isClosed()){
            try(Socket client=socket.accept()){
                if(!local(client.getInetAddress()))continue;
                client.setSoTimeout(2000);
                boolean ok=StatusWire.serve(client.getInputStream(),client.getOutputStream(),pairingCode(prefs),snapshot);
                if(!ok)Thread.sleep(850); // throttle wrong pairing attempts
            }catch(Exception e){if(!socket.isClosed())android.util.Log.d("OrganizerStatus","Client ended");}
        }
    }
    synchronized void stop(){
        running=false;
        if(registration!=null&&nsd!=null){try{nsd.unregisterService(registration);}catch(Exception ignored){}registration=null;}
        if(listener!=null){try{listener.close();}catch(IOException ignored){}listener=null;}
    }
    static String addresses(){
        List<String> ips=new ArrayList<>();
        try{Enumeration<NetworkInterface> nets=NetworkInterface.getNetworkInterfaces();while(nets.hasMoreElements()){
            NetworkInterface n=nets.nextElement();if(!n.isUp()||n.isLoopback())continue;
            Enumeration<InetAddress> addrs=n.getInetAddresses();while(addrs.hasMoreElements()){
                InetAddress a=addrs.nextElement();if(a instanceof Inet4Address&&a.isSiteLocalAddress())ips.add(a.getHostAddress());
            }
        }}catch(Exception ignored){}
        return ips.isEmpty()?"Connect to Wi-Fi":String.join(", ",ips);
    }
}
