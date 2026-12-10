package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.data.SessionMetrics;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.forward.ForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.core.resources.CleanupFailures;
import com.chads.localvpn.vpn.lifecycle.ManagedSession;
import com.chads.localvpn.vpn.lifecycle.SessionToken;
import hev.htproxy.TProxyService;
import java.io.File;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;

public final class FullTunnel implements ManagedSession {
    private final VpnService service;
    private final VpnConfiguration settings;
    private final SessionToken token;
    private LocalSocksServer proxy;
    private ParcelFileDescriptor tun;
    private File config;
    private boolean nativeStarted;
    private boolean nativeCleanupUncertain;

    public FullTunnel(VpnService service, VpnConfiguration settings, SessionToken token) {
        this.service = service;
        this.settings = settings;
        this.token = token;
    }

    public void start() throws Exception {
        SocketProtection protection = new SocketProtection() {
            public boolean protect(Socket socket) { return service.protect(socket); }
            public boolean protect(DatagramSocket socket) { return service.protect(socket); }
        };
        ForwardingPolicy policy = new ForwardingPolicy(settings.domains, settings.destinations,
            settings.resolver, protection, (kind, detail) -> {
                SessionMetrics.event(token, kind);
                ActivityLog.add(token, kind, detail);
            });
        proxy = new LocalSocksServer(protection, policy);
        config = File.createTempFile("local-tunnel-", ".yml", service.getCacheDir());
        NativeTunnelConfigWriter.write(config, proxy);
        if (!token.isActive()) {
            return;
        }
        tun = FullTrafficInterfaceFactory.open(service);
        if (!token.isActive()) {
            return;
        }
        try {
            nativeStarted = TProxyService.TProxyStartService(config.getAbsolutePath(), tun.getFd());
        } catch (RuntimeException | LinkageError uncertainStart) {
            nativeCleanupUncertain = true;
            throw uncertainStart;
        }
        if (!nativeStarted) throw new IOException("Packet engine did not start");
    }

    public boolean healthy() {
        return nativeStarted && proxy != null && proxy.healthy() && TProxyService.TProxyIsRunning();
    }
    public String label() { return settings.mode.label; }

    public void sample() {
        if (proxy != null) SessionMetrics.bytes(token, proxy.sent.get(), proxy.received.get(), false);
    }

    public void close() throws Exception {
        token.cancel();
        CleanupFailures cleanup = new CleanupFailures();
        if (proxy != null) cleanup.attempt(proxy::cancel);
        if (nativeCleanupUncertain) {
            IOException unconfirmed = new IOException("Native termination remains unconfirmed; TUN retained");
            if (proxy != null) {
                try { proxy.close(); } catch (IOException proxyFailure) { unconfirmed.addSuppressed(proxyFailure); }
            }
            throw unconfirmed;
        }
        if (nativeStarted) {
            try {
                if (!TProxyService.TProxyStopService()) throw new IOException("Native termination not confirmed");
                nativeStarted = false;
            } catch (Exception | LinkageError error) {
                nativeCleanupUncertain = true;
                if (proxy != null) {
                    try { proxy.close(); } catch (IOException proxyFailure) { error.addSuppressed(proxyFailure); }
                }
                throw new IOException("Native termination not confirmed; TUN retained", error);
            }
        }
        if (proxy != null) cleanup.attempt(() -> {
            proxy.close();
            SessionMetrics.bytes(token, proxy.sent.get(), proxy.received.get(), true);
            proxy = null;
        });
        if (tun != null) cleanup.attempt(() -> { tun.close(); tun = null; });
        if (config != null) cleanup.attempt(() -> {
            if (config.exists() && !config.delete()) throw new IOException("Temporary configuration deletion failed");
            config = null;
        });
        cleanup.throwIfAny();
    }
}
