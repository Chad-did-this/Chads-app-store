package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class UdpRelay {
    private final SocketProtection protection;
    private final ForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent,received;

    public UdpRelay(SocketProtection protection,ForwardingPolicy policy,ExecutorService workers,AtomicLong sent,AtomicLong received) {
        this.protection=protection;
        this.policy=policy;
        this.workers=workers;
        this.sent=sent;
        this.received=received;
    }

    public void run(Socket control,DataOutputStream response,int requestedPort) throws IOException {
        try(DatagramSocket relay=new DatagramSocket(0,LocalSocksServer.LOOPBACK);
            DatagramSocket upstream=new DatagramSocket(null)) {
            if(!protection.protect(upstream)) throw new IOException("VPN bypass failed");
            upstream.bind(new InetSocketAddress(0));
            AtomicInteger clientPort=new AtomicInteger(requestedPort);
            ConcurrentHashMap<InetSocketAddress,Long> contacted=new ConcurrentHashMap<>();
            LocalSocksServer.reply(response,0,new SocksAddress(LocalSocksServer.LOOPBACK,relay.getLocalPort()));
            Future<?> outgoing=workers.submit(()->send(relay,upstream,clientPort,contacted));
            Future<?> incoming=workers.submit(()->receive(relay,upstream,clientPort,contacted));
            try { while(control.getInputStream().read()!=-1) {} }
            finally { relay.close();upstream.close();outgoing.cancel(true);incoming.cancel(true); }
        }
    }

    private void send(DatagramSocket relay,DatagramSocket upstream,AtomicInteger clientPort,ConcurrentHashMap<InetSocketAddress,Long> contacted) {
        byte[] buffer=new byte[65535];
        while(!relay.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
                relay.receive(packet);
                if(!packet.getAddress().equals(LocalSocksServer.LOOPBACK)) continue;
                if(clientPort.get()!=0 && packet.getPort()!=clientPort.get()) continue;
                DataInputStream in=new DataInputStream(new ByteArrayInputStream(buffer,0,packet.getLength()));
                if(in.readUnsignedShort()!=0 || in.readUnsignedByte()!=0) continue;
                SocksAddress target=SocksAddress.read(in);
                if(!policy.allows(target)) continue;
                clientPort.compareAndSet(0,packet.getPort());
                byte[] payload = new byte[in.available()];
                in.readFully(payload);
                if(target.port==53) {
                    reply(relay,clientPort.get(),target,policy.dns(payload));
                    continue;
                }
                long now=System.nanoTime();
                contacted.entrySet().removeIf(e->now-e.getValue()>TimeUnit.MINUTES.toNanos(2));
                InetSocketAddress destination=new InetSocketAddress(target.address,target.port);
                if(contacted.size()>=64 && !contacted.containsKey(destination)) continue;
                if(contacted.put(destination,now)==null) policy.event("UDP",target.toString());
                upstream.send(new DatagramPacket(payload,payload.length,destination));
                sent.addAndGet(payload.length);
            } catch(IOException | RuntimeException ignored) {}
        }
    }

    private void receive(DatagramSocket relay,DatagramSocket upstream,AtomicInteger clientPort,ConcurrentHashMap<InetSocketAddress,Long> contacted) {
        byte[] buffer=new byte[65507];
        while(!upstream.isClosed() && !Thread.currentThread().isInterrupted()) {
            try {
                DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
                upstream.receive(packet);
                Long last=contacted.get(packet.getSocketAddress());
                if(last==null || System.nanoTime()-last>TimeUnit.MINUTES.toNanos(2) || clientPort.get()==0) continue;
                byte[] payload=java.util.Arrays.copyOf(buffer,packet.getLength());
                reply(relay,clientPort.get(),new SocksAddress(packet.getAddress(),packet.getPort()),payload);
                received.addAndGet(payload.length);
            } catch(IOException | RuntimeException ignored) {}
        }
    }

    private static void reply(DatagramSocket relay,int port,SocksAddress target,byte[] payload) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeShort(0);
        out.writeByte(0);
        target.write(out);
        out.write(payload);
        byte[] frame=bytes.toByteArray();
        if(frame.length<=65507) relay.send(new DatagramPacket(frame,frame.length,LocalSocksServer.LOOPBACK,port));
    }
}
