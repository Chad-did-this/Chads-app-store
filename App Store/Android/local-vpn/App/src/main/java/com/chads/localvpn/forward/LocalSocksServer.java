package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class LocalSocksServer implements AutoCloseable {
    static final InetAddress LOOPBACK;
    static { try { LOOPBACK = InetAddress.getByName("127.0.0.1"); } catch (IOException e) { throw new ExceptionInInitializerError(e); } }
    private final ServerSocket listener;
    private final SocketProtection protection;
    private final ForwardingPolicy policy;
    private final String password = UUID.randomUUID().toString().replace("-", "");
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private final ExecutorService workers = Executors.newFixedThreadPool(32);
    private final ExecutorService controls = Executors.newFixedThreadPool(16);
    private final Semaphore slots = new Semaphore(16);
    private final Thread acceptor;
    public final AtomicLong sent = new AtomicLong(), received = new AtomicLong();
    private volatile boolean active = true;

    public LocalSocksServer(SocketProtection protection, ForwardingPolicy policy) throws IOException {
        this.protection = protection;
        this.policy = policy;
        listener = new ServerSocket(0,32,LOOPBACK);
        acceptor = new Thread(this::accept,"local-socks-listener");
        acceptor.start();
    }

    public int port() { return listener.getLocalPort(); }
    public String password() { return password; }

    private void accept() {
        while (active) {
            try {
                Socket client = listener.accept();
                if (!slots.tryAcquire()) { client.close(); continue; }
                clients.add(client);
                try { controls.execute(() -> handle(client)); }
                catch (RejectedExecutionException e) { clients.remove(client); client.close(); slots.release(); }
            } catch (IOException e) { if (active) policy.event("ERROR","Local proxy listener failed"); break; }
        }
    }

    private void authenticate(DataInputStream in, DataOutputStream out) throws IOException {
        if (in.readUnsignedByte()!=5) throw new IOException("Invalid SOCKS version");
        int count=in.readUnsignedByte();
        boolean supported=false;
        for (int i=0;i<count;i++) if(in.readUnsignedByte()==2) supported=true;
        out.write(new byte[]{5,(byte)(supported?2:255)});
        out.flush();
        if (!supported || in.readUnsignedByte()!=1) throw new IOException("Authentication required");
        byte[] user=new byte[in.readUnsignedByte()]; in.readFully(user);
        byte[] pass=new byte[in.readUnsignedByte()]; in.readFully(pass);
        boolean ok=MessageDigest.isEqual(user,"localvpn".getBytes(StandardCharsets.US_ASCII)) && MessageDigest.isEqual(pass,password.getBytes(StandardCharsets.US_ASCII));
        out.write(new byte[]{1,(byte)(ok?0:1)}); out.flush();
        if (!ok) throw new IOException("Authentication failed");
    }

    static void reply(DataOutputStream out,int code,SocksAddress address) throws IOException {
        out.write(new byte[]{5,(byte)code,0}); address.write(out); out.flush();
    }

    private void handle(Socket client) {
        try (Socket ignored=client) {
            client.setSoTimeout(10000);
            DataInputStream in=new DataInputStream(client.getInputStream());
            DataOutputStream out=new DataOutputStream(client.getOutputStream());
            authenticate(in,out);
            if(in.readUnsignedByte()!=5) throw new IOException("Invalid request");
            int command=in.readUnsignedByte();
            if(in.readUnsignedByte()!=0) throw new IOException("Invalid reserved byte");
            SocksAddress target=SocksAddress.read(in);
            if(command==1) {
                if(!policy.allows(target)) { reply(out,2,new SocksAddress(LOOPBACK,0)); return; }
                if(target.port==53) { reply(out,0,new SocksAddress(LOOPBACK,0)); DnsTcpSession.run(in,out,policy); }
                else new TcpRelay(protection,policy,workers,sent,received).run(client,target,out);
            } else if(command==3) {
                client.setSoTimeout(0);
                new UdpRelay(protection,policy,workers,sent,received).run(client,out,target.port);
            } else reply(out,7,new SocksAddress(LOOPBACK,0));
        } catch(IOException | RuntimeException ignored) {
        } finally { clients.remove(client); slots.release(); }
    }

    public void close() {
        active=false;
        try { listener.close(); } catch(IOException ignored) {}
        for(Socket client:clients) try { client.close(); } catch(IOException ignored) {}
        controls.shutdownNow();
        workers.shutdownNow();
    }
}
