package com.chads.localvpn.vpn;

import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.core.concurrency.WorkerTermination;
import com.chads.localvpn.data.SessionMetrics;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import com.chads.localvpn.vpn.lifecycle.SessionToken;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

public final class VpnPacketReader implements AutoCloseable {
    private final Thread reader;

    public VpnPacketReader(SessionToken token, FileInputStream input, boolean firewall,
            Executor workers, DnsPacketHandler handler, Runnable failed) {
        reader = new Thread(() -> read(token, input, firewall, workers, handler, failed), "vpn-reader-" + token.id);
    }

    public void start() { reader.start(); }
    public boolean healthy() { return reader.isAlive(); }
    public void close() throws IOException {
        reader.interrupt();
        WorkerTermination.await(reader, 2000);
    }

    private void read(SessionToken token, FileInputStream input, boolean firewall,
            Executor workers, DnsPacketHandler handler, Runnable failed) {
        try {
            byte[] buffer = new byte[32768];
            while (token.isActive()) {
                int length = input.read(buffer);
                if (length < 0) break;
                if (length == 0) continue;
                if (firewall) { SessionMetrics.event(token, "DROP"); continue; }
                Ipv4DnsPacket packet = Ipv4DnsPacket.parse(buffer, length);
                if (packet == null) { SessionMetrics.event(token, "DROP"); continue; }
                try { workers.execute(() -> handler.handle(packet)); }
                catch (RejectedExecutionException fullQueue) {
                    SessionMetrics.event(token, "DNS ERROR");
                    ActivityLog.add(token, "DNS ERROR", "DNS queue unavailable");
                }
            }
        } catch (IOException | RuntimeException readFailure) {
            if (token.isActive()) ActivityLog.add(token, "ERROR", "VPN interface read failed");
        } finally { if (token.isActive()) failed.run(); }
    }
}
