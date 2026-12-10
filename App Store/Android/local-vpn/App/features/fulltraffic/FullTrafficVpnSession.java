package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.core.resources.ResourceCleanupErrorCollector;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import hev.htproxy.TProxyService;
import java.io.File;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;

public final class FullTrafficVpnSession implements ManagedVpnSession {
    private final VpnService vpnService;
    private final VpnConfiguration vpnConfiguration;
    private final VpnSessionCancellationToken sessionCancellationToken;
    private LocalSocksServer localSocksServer;
    private ParcelFileDescriptor vpnInterfaceDescriptor;
    private File nativeTunnelConfigurationFile;
    private boolean nativeEngineStarted;
    private boolean nativeEngineTerminationUnconfirmed;

    public FullTrafficVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration, VpnSessionCancellationToken sessionCancellationToken) {
        this.vpnService = vpnService;
        this.vpnConfiguration = vpnConfiguration;
        this.sessionCancellationToken = sessionCancellationToken;
    }

    public void start() throws Exception {
        SocketProtection socketProtection = new SocketProtection() {
            public boolean protect(Socket socket) {

                return vpnService.protect(socket);
            }
            public boolean protect(DatagramSocket socket) {

                return vpnService.protect(socket);
            }
        };
        TrafficForwardingPolicy trafficForwardingPolicy = new TrafficForwardingPolicy(vpnConfiguration.domains, vpnConfiguration.destinations,
            vpnConfiguration.resolver, socketProtection, (eventType, eventDetails) -> {
                VpnSessionStatistics.recordNetworkEventStatistics(sessionCancellationToken, eventType);
                VpnActivityLog.add(sessionCancellationToken, eventType, eventDetails);
            });
        localSocksServer = new LocalSocksServer(socketProtection, trafficForwardingPolicy);

        nativeTunnelConfigurationFile = File.createTempFile("local-tunnel-", ".yml", vpnService.getCacheDir());
        NativeTunnelConfigWriter.write(nativeTunnelConfigurationFile, localSocksServer);

        if (!sessionCancellationToken.isActive()) {
            return;
        }
        vpnInterfaceDescriptor = FullTrafficInterfaceFactory.open(vpnService);

        if (!sessionCancellationToken.isActive()) {
            return;
        }
        try {
            nativeEngineStarted = TProxyService.TProxyStartService(nativeTunnelConfigurationFile.getAbsolutePath(), vpnInterfaceDescriptor.getFd());
        } catch (RuntimeException | LinkageError uncertainStart) {
            nativeEngineTerminationUnconfirmed = true;
            throw uncertainStart;
        }
        if (!nativeEngineStarted) {
            throw new IOException("Packet engine did not start");
        }
    }

    public boolean healthy() {
        return nativeEngineStarted && localSocksServer != null && localSocksServer.healthy() && TProxyService.TProxyIsRunning();
    }
    public String label() {

        return vpnConfiguration.mode.label;
    }

    public void sample() {
        if (localSocksServer != null) VpnSessionStatistics.updateTransferredByteTotals(sessionCancellationToken, localSocksServer.sent.get(), localSocksServer.received.get(), false);
    }

    public void close() throws Exception {
        sessionCancellationToken.cancel();
        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        if (localSocksServer != null) cleanupErrors.attempt(localSocksServer::cancel);
        if (nativeEngineTerminationUnconfirmed) {
            IOException terminationFailure = new IOException("Native termination remains unconfirmed; TUN retained");
            if (localSocksServer != null) {
                try { localSocksServer.close(); } catch (IOException proxyFailure) { terminationFailure.addSuppressed(proxyFailure); }
            }
            throw terminationFailure;
        }
        if (nativeEngineStarted) {
            try {
                if (!TProxyService.TProxyStopService()) {
                    throw new IOException("Native termination not confirmed");
                }
                nativeEngineStarted = false;
            } catch (Exception | LinkageError error) {
                nativeEngineTerminationUnconfirmed = true;
                if (localSocksServer != null) {
                    try { localSocksServer.close(); } catch (IOException proxyFailure) { error.addSuppressed(proxyFailure); }
                }
                throw new IOException("Native termination not confirmed; TUN retained", error);
            }
        }
        if (localSocksServer != null) cleanupErrors.attempt(() -> {
            localSocksServer.close();
            VpnSessionStatistics.updateTransferredByteTotals(sessionCancellationToken, localSocksServer.sent.get(), localSocksServer.received.get(), true);
            localSocksServer = null;
        });
        if (vpnInterfaceDescriptor != null) {
            cleanupErrors.attempt(() -> {
                vpnInterfaceDescriptor.close();
                vpnInterfaceDescriptor = null;
            });
        }
        if (nativeTunnelConfigurationFile != null) cleanupErrors.attempt(() -> {
            if (nativeTunnelConfigurationFile.exists() && !nativeTunnelConfigurationFile.delete()) {
                throw new IOException("Temporary configuration deletion failed");
            }
            nativeTunnelConfigurationFile = null;
        });
        cleanupErrors.throwIfAny();
    }
}
