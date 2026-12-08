package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.*;
import com.chads.localvpn.forward.*;
import hev.htproxy.TProxyService;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public final class FullTunnel implements AutoCloseable {
    private final VpnService service;
    private LocalSocksServer proxy;
    private ParcelFileDescriptor tun;
    private File config;
    private boolean nativeStarted;

    public FullTunnel(VpnService service) { this.service=service; }

    public void start(Settings settings) throws IOException, android.content.pm.PackageManager.NameNotFoundException {
        SocketProtection protection=new SocketProtection() {
            public boolean protect(Socket socket) { return service.protect(socket); }
            public boolean protect(DatagramSocket socket) { return service.protect(socket); }
        };
        ForwardingPolicy policy=new ForwardingPolicy(settings.domains(),settings.destinations(),settings.resolver(),protection,(kind,detail)->{
            ActivityLog.add(kind,detail);
            if(kind.equals("BLOCK")||kind.equals("DNS BLOCK")) ActivityLog.blocked.incrementAndGet();
            else if(kind.equals("DNS ALLOW")) ActivityLog.allowed.incrementAndGet();
            else if(kind.contains("ERROR")) ActivityLog.errors.incrementAndGet();
        });
        proxy=new LocalSocksServer(protection,policy);
        config=File.createTempFile("local-tunnel-",".yml",service.getCacheDir());
        String yaml="tunnel:\n  mtu: 1500\n  ipv4: 10.77.0.1\n  ipv6: 'fd77::1'\nsocks5:\n  port: "+proxy.port()+"\n  address: 127.0.0.1\n  udp: udp\n  username: localvpn\n  password: '"+proxy.password()+"'\nmisc:\n  max-session-count: 128\n  connect-timeout: 10000\n  tcp-read-write-timeout: 120000\n  udp-read-write-timeout: 60000\n";
        try(FileOutputStream out=new FileOutputStream(config)) {out.write(yaml.getBytes(StandardCharsets.UTF_8));}
        tun=service.new Builder().setSession("Local VPN - full traffic").setMtu(1500)
            .addAddress("10.77.0.1",32).addAddress("fd77::1",128)
            .addRoute("0.0.0.0",0).addRoute("::",0).addDnsServer("10.77.0.2")
            .addDisallowedApplication(service.getPackageName()).establish();
        if(tun==null) throw new IOException("VPN permission unavailable");
        nativeStarted=TProxyService.TProxyStartService(config.getAbsolutePath(),tun.getFd());
        if(!nativeStarted) throw new IOException("Packet engine did not start");
    }
    public boolean running() { return nativeStarted && TProxyService.TProxyIsRunning(); }
    public long sent() {return proxy==null?0:proxy.sent.get();}
    public long received() {return proxy==null?0:proxy.received.get();}
    public void close() {
        try { if(nativeStarted) TProxyService.TProxyStopService(); }
        finally {
            nativeStarted=false;
            if(proxy!=null)proxy.close();
            if(tun!=null)try{tun.close();}catch(IOException ignored){}
            if(config!=null)config.delete();
        }
    }
}
