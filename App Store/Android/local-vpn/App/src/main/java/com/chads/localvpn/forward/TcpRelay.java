package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class TcpRelay {
    private final SocketProtection protection;
    private final ForwardingPolicy policy;
    private final ExecutorService workers;
    private final AtomicLong sent,received;
    public TcpRelay(SocketProtection protection, ForwardingPolicy policy, ExecutorService workers, AtomicLong sent, AtomicLong received) {
        this.protection=protection; this.policy=policy; this.workers=workers; this.sent=sent; this.received=received;
    }
    public void run(Socket client,SocksAddress target,DataOutputStream response) throws IOException {
        try(Socket upstream=new Socket()) {
            try {
                if (!protection.protect(upstream)) {
                    policy.failure(FailureReason.PROTECT_FAILED);
                    LocalSocksServer.reply(response,5,new SocksAddress(LocalSocksServer.LOOPBACK,0));
                    return;
                }
                upstream.connect(new InetSocketAddress(target.address,target.port),10000);
            } catch (IOException error) {
                FailureReason reason = error instanceof SocketTimeoutException
                    ? FailureReason.UPSTREAM_CONNECT_TIMEOUT : FailureReason.UPSTREAM_CONNECT_FAILED;
                policy.failure(reason);
                LocalSocksServer.reply(response,5,new SocksAddress(LocalSocksServer.LOOPBACK,0));
                return;
            }
            client.setSoTimeout(120000); upstream.setSoTimeout(120000);
            LocalSocksServer.reply(response,0,new SocksAddress(LocalSocksServer.LOOPBACK,0));
            policy.event("TCP",target.toString());
            Future<?> down=workers.submit(()->copy(upstream,client,received));
            try { copy(client,upstream,sent); down.get(120,TimeUnit.SECONDS); }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            catch(ExecutionException | TimeoutException ignored) {}
            finally { down.cancel(true); }
        }
    }
    private static void copy(Socket from, Socket to,AtomicLong counter) {
        try {
            byte[] buffer=new byte[16384]; InputStream in=from.getInputStream(); OutputStream out=to.getOutputStream();
            int n; while((n=in.read(buffer))!=-1) { out.write(buffer,0,n); counter.addAndGet(n); }
            to.shutdownOutput();
        } catch(IOException e) { try { from.close(); }catch(IOException ignored){} try {to.close();}catch(IOException ignored){} }
    }
}
