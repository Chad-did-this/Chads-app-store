package com.chads.localvpn.vpn;

import com.chads.localvpn.data.NetworkLimits;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.core.concurrency.WorkerTermination;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnMode;
import com.chads.localvpn.dns.DnsResolver;
import com.chads.localvpn.dns.DomainRules;
import com.chads.localvpn.core.resources.CleanupFailures;
import com.chads.localvpn.vpn.lifecycle.ManagedSession;
import com.chads.localvpn.vpn.lifecycle.SessionToken;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class PacketVpnSession implements ManagedSession {
    private final VpnService service;
    private final VpnConfiguration config;
    private final SessionToken token;
    private final Runnable failed;
    private ParcelFileDescriptor tun;
    private DnsResolver resolver;
    private ThreadPoolExecutor workers;
    private VpnPacketReader reader;
    private FileInputStream input;
    private FileOutputStream output;

    public PacketVpnSession(VpnService service, VpnConfiguration config, SessionToken token, Runnable failed) {
        this.service = service; this.config = config; this.token = token; this.failed = failed;
    }

    public void start() throws Exception {
        if (!token.isActive()) return;
        boolean firewall = config.mode == VpnMode.FIREWALL;
        DomainRules rules = new DomainRules(config.domains);
        if (!firewall) resolver = new DnsResolver(service, config.resolver);
        if (!token.isActive()) return;
        tun = VpnInterfaceFactory.open(service, config);
        if (!token.isActive()) return;
        input = new ParcelFileDescriptor.AutoCloseInputStream(tun.dup());
        DnsPacketHandler handler = null;
        if (!firewall) {
            output = new ParcelFileDescriptor.AutoCloseOutputStream(tun.dup());
            workers = new ThreadPoolExecutor(NetworkLimits.DNS_WORKERS, NetworkLimits.DNS_WORKERS, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(NetworkLimits.DNS_QUEUE_CAPACITY), new ThreadPoolExecutor.AbortPolicy());
            handler = new DnsPacketHandler(token, rules, resolver, output);
        }
        reader = new VpnPacketReader(token, input,
            firewall, workers, handler, failed);
        if (token.isActive()) reader.start();
    }

    public boolean healthy() { return reader != null && reader.healthy(); }
    public String label() { return config.mode.label; }
    public void sample() {}

    public void close() throws Exception {
        token.cancel();
        CleanupFailures cleanup = new CleanupFailures();
        if (resolver != null) cleanup.attempt(() -> { resolver.close(); resolver = null; });
        if (tun != null) cleanup.attempt(() -> { tun.close(); tun = null; });
        if (input != null) cleanup.attempt(() -> { input.close(); input = null; });
        if (output != null) cleanup.attempt(() -> { output.close(); output = null; });
        if (reader != null) cleanup.attempt(() -> { reader.close(); reader = null; });
        if (workers != null) cleanup.attempt(() -> { WorkerTermination.shutdown(workers, NetworkLimits.WORKER_STOP_TIMEOUT_MS); workers = null; });
        cleanup.throwIfAny();
    }
}
