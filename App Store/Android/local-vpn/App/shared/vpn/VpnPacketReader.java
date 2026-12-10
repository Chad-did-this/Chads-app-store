package com.chads.localvpn.vpn;

import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

public final class VpnPacketReader implements AutoCloseable {
    private final Thread reader;

    public VpnPacketReader(VpnSessionCancellationToken token, FileInputStream input, boolean firewall,
            Executor workers, DnsPacketHandler handler, Runnable failed) {
        reader = new Thread(() -> read(token, input, firewall, workers, handler, failed), "vpn-reader-" + token.id);
    }

    public void start() { reader.start(); }
    public boolean healthy() {

        return reader.isAlive();
    }
    public void close() throws IOException {
        reader.interrupt();
        WorkerShutdownManager.await(reader, 2000);
    }

    private void read(VpnSessionCancellationToken token, FileInputStream input, boolean firewall,
            Executor workers, DnsPacketHandler handler, Runnable failed) {
        try {
            byte[] buffer = new byte[32768];
            while (token.isActive()) {
                int length = input.read(buffer);
                if (length < 0) {
                    break;
                }
                if (length == 0) {
                    continue;
                }
                if (firewall) { VpnSessionStatistics.recordNetworkEventStatistics(token, "DROP"); continue; }
                Ipv4DnsPacket packet = Ipv4DnsPacket.parse(buffer, length);
                if (packet == null) { VpnSessionStatistics.recordNetworkEventStatistics(token, "DROP"); continue; }
                try { workers.execute(() -> handler.handle(packet)); }
                catch (RejectedExecutionException fullQueue) {
                    VpnSessionStatistics.recordNetworkEventStatistics(token, "DNS ERROR");
                    VpnActivityLog.add(token, "DNS ERROR", "DNS queue unavailable");
                }
            }
        } catch (IOException | RuntimeException readFailure) {
            if (token.isActive()) VpnActivityLog.add(token, "ERROR", "VPN interface read failed");
        } finally { if (token.isActive()) failed.run(); }
    }
}
