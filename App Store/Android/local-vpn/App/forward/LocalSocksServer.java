package com.chads.localvpn.forward;

import com.chads.localvpn.core.concurrency.WorkerTermination;
import com.chads.localvpn.core.resources.CleanupFailures;
import java.io.*;
import java.net.*;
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
    private final SocksAuthenticator authenticator = new SocksAuthenticator(password);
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
    public boolean healthy() { return active && !listener.isClosed() && acceptor.isAlive(); }

    private void accept() {
        while (active) {
            try {
                Socket client = listener.accept();
                if (!slots.tryAcquire()) {
                    policy.failure(FailureReason.ADMISSION_FULL);
                    client.close();
                    continue;
                }
                clients.add(client);
                try { controls.execute(() -> handle(client)); }
                catch (RejectedExecutionException e) { clients.remove(client); client.close(); slots.release(); }
            } catch (IOException e) { if (active) policy.failure(FailureReason.PROXY_LISTENER_FAILED); break; }
        }
    }

    static void reply(DataOutputStream out,int code,SocksAddress address) throws IOException {
        out.write(new byte[]{5,(byte)code,0}); address.write(out); out.flush();
    }

    private void handle(Socket client) {
        boolean authenticated = false;
        try (Socket ignored=client) {
            client.setSoTimeout(10000);
            DataInputStream in=new DataInputStream(client.getInputStream());
            DataOutputStream out=new DataOutputStream(client.getOutputStream());
            if (!authenticator.authenticate(in, out)) {
                policy.failure(FailureReason.AUTH_REJECTED);
                return;
            }
            authenticated = true;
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
        } catch (EOFException expectedClose) {
            if (active) policy.failure(FailureReason.EXPECTED_EOF);
        } catch (SocketTimeoutException timeout) {
            if (active) policy.failure(authenticated ? FailureReason.CONNECTION_IO_FAILED : FailureReason.HANDSHAKE_TIMEOUT);
        } catch (IOException | RuntimeException failure) {
            if (active) policy.failure(authenticated ? FailureReason.CONNECTION_IO_FAILED : FailureReason.MALFORMED_REQUEST);
        } finally { clients.remove(client); slots.release(); }
    }

    public void close() throws IOException {
        active = false;
        CleanupFailures cleanup = new CleanupFailures();
        cleanup.attempt(listener::close);
        cleanup.attempt(() -> WorkerTermination.await(acceptor, 2000));
        for (Socket client : clients) cleanup.attempt(client::close);
        cleanup.attempt(() -> WorkerTermination.shutdown(controls, 2000));
        cleanup.attempt(() -> WorkerTermination.shutdown(workers, 2000));
        cleanup.throwIfAny();
    }
}
