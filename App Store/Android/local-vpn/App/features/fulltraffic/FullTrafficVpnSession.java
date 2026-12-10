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

    @Override
    public void startSessionEngine() throws Exception {

        SocketProtection socketProtection = createVpnSocketProtection();

        startLocalSocksProxy(socketProtection);

        writeNativeTunnelConfiguration();

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        vpnInterfaceDescriptor = FullTrafficInterfaceFactory.establishFullTrafficVpnInterface(vpnService);

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        startNativePacketEngine();
    }

    private SocketProtection createVpnSocketProtection() {

        return new SocketProtection() {

            @Override
            public boolean protectSocketFromVpnRouting(Socket socket) {

                return vpnService.protect(socket);
            }

            @Override
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) {

                return vpnService.protect(socket);
            }
        };
    }

    private void startLocalSocksProxy(SocketProtection socketProtection) throws IOException {

        TrafficForwardingPolicy trafficForwardingPolicy = new TrafficForwardingPolicy(
            vpnConfiguration.domainBlockingRulesText, vpnConfiguration.ipAndPortBlockingRulesText, vpnConfiguration.dnsResolverAddress,
            socketProtection, (eventType, eventDetails) -> {

                VpnSessionStatistics.recordNetworkEventStatistics(sessionCancellationToken, eventType);

                VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, eventType, eventDetails);
            });

        localSocksServer = new LocalSocksServer(socketProtection, trafficForwardingPolicy);
    }

    private void writeNativeTunnelConfiguration() throws IOException {

        nativeTunnelConfigurationFile = File.createTempFile("local-tunnel-", ".yml",
            vpnService.getCacheDir());

        NativeTunnelConfigWriter.writeNativeTunnelConfigurationFile(nativeTunnelConfigurationFile, localSocksServer);
    }

    private void startNativePacketEngine() throws IOException {

        try {

            nativeEngineStarted = TProxyService.TProxyStartService(
                nativeTunnelConfigurationFile.getAbsolutePath(), vpnInterfaceDescriptor.getFd());

        } catch (RuntimeException | LinkageError uncertainStart) {

            nativeEngineTerminationUnconfirmed = true;

            throw uncertainStart;
        }

        if (!nativeEngineStarted) {
            throw new IOException("Packet engine did not start");
        }
    }

    public boolean isSessionEngineHealthy() {

        return nativeEngineStarted
            && isLocalSocksProxyHealthy()
            && TProxyService.TProxyIsRunning();
    }

    private boolean isLocalSocksProxyHealthy() {

        return localSocksServer != null && localSocksServer.isProxyHealthy();
    }

    public String getSessionDisplayName() {

        return vpnConfiguration.operatingMode.displayLabel;
    }

    public void updateSessionTrafficStatistics() {

        if (localSocksServer != null) {

            VpnSessionStatistics.updateTransferredByteTotals(sessionCancellationToken,
                localSocksServer.forwardedSentByteCount.get(), localSocksServer.forwardedReceivedByteCount.get(), false);
        }
    }

    @Override
    public void close() throws Exception {

        sessionCancellationToken.cancel();

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();

        if (localSocksServer != null) {

            cleanupErrors.attemptResourceCleanup(localSocksServer::cancelProxyConnections);
        }

        stopNativePacketEngineBeforeReleasingInterface();

        closeProxyAndRecordFinalStatistics(cleanupErrors);

        closeVpnInterface(cleanupErrors);

        deleteTemporaryNativeConfiguration(cleanupErrors);

        cleanupErrors.throwCollectedCleanupErrors();
    }

    private void stopNativePacketEngineBeforeReleasingInterface() throws IOException {

        if (nativeEngineTerminationUnconfirmed) {

            IOException terminationFailure = new IOException(
                "Native termination remains unconfirmed; TUN retained");

            closeProxyAndAttachFailure(terminationFailure);

            throw terminationFailure;
        }

        if (nativeEngineStarted) {

            try {

                if (!TProxyService.TProxyStopService()) {
                    throw new IOException("Native termination not confirmed");
                }

                nativeEngineStarted = false;

            } catch (Exception | LinkageError nativeStopFailure) {

                nativeEngineTerminationUnconfirmed = true;

                closeProxyAndAttachFailure(nativeStopFailure);

                throw new IOException("Native termination not confirmed; TUN retained",
                    nativeStopFailure);
            }
        }
    }

    private void closeProxyAndAttachFailure(Throwable nativeTerminationFailure) {

        if (localSocksServer != null) {

            try {

                localSocksServer.close();

            } catch (IOException proxyCleanupFailure) {

                nativeTerminationFailure.addSuppressed(proxyCleanupFailure);
            }
        }
    }

    private void closeProxyAndRecordFinalStatistics(ResourceCleanupErrorCollector cleanupErrors) {

        if (localSocksServer != null) {

            cleanupErrors.attemptResourceCleanup(() -> {

                localSocksServer.close();

                VpnSessionStatistics.updateTransferredByteTotals(sessionCancellationToken,
                    localSocksServer.forwardedSentByteCount.get(), localSocksServer.forwardedReceivedByteCount.get(), true);

                localSocksServer = null;
            });
        }
    }

    private void closeVpnInterface(ResourceCleanupErrorCollector cleanupErrors) {

        if (vpnInterfaceDescriptor != null) {

            cleanupErrors.attemptResourceCleanup(() -> {

                vpnInterfaceDescriptor.close();

                vpnInterfaceDescriptor = null;
            });
        }
    }

    private void deleteTemporaryNativeConfiguration(ResourceCleanupErrorCollector cleanupErrors) {

        if (nativeTunnelConfigurationFile != null) {

            cleanupErrors.attemptResourceCleanup(() -> {

                if (nativeTunnelConfigurationFile.exists() && !nativeTunnelConfigurationFile.delete()) {
                    throw new IOException("Temporary configuration deletion failed");
                }

                nativeTunnelConfigurationFile = null;
            });
        }
    }
}
