package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.NetworkLimits;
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
    private volatile LocalSocksServer localSocksServer;
    private ParcelFileDescriptor vpnInterfaceDescriptor;
    private File nativeTunnelConfigurationFile;
    private final NativePacketEngineOwner nativeEngineOwner = new NativePacketEngineOwner(
        new NativePacketEngineOwner.NativeEngineOperations() {

            public boolean startEngine(String configurationPath, int interfaceDescriptor) {

                return TProxyService.TProxyStartService(configurationPath, interfaceDescriptor);
            }

            public boolean stopEngineAndJoinThread() {

                return TProxyService.TProxyStopService();
            }

            public boolean isEngineRunning() {

                return TProxyService.TProxyIsRunning();
            }
        }, NetworkLimits.NATIVE_TERMINATION_WAIT_MILLISECONDS);

    public FullTrafficVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration, VpnSessionCancellationToken sessionCancellationToken) {

        this.vpnService = vpnService;
        this.vpnConfiguration = vpnConfiguration;
        this.sessionCancellationToken = sessionCancellationToken;
    }

    @Override
    public void startSessionEngine() throws Exception {

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        SocketProtection socketProtection = createVpnSocketProtection();

        startLocalSocksProxy(socketProtection);

        if (!sessionCancellationToken.isActive()) {
            return;
        }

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

        if (sessionCancellationToken.isActive()) {
            localSocksServer.startProxy();
        }
    }

    private void writeNativeTunnelConfiguration() throws IOException {

        nativeTunnelConfigurationFile = File.createTempFile("local-tunnel-", ".yml",
            vpnService.getCacheDir());

        NativeTunnelConfigWriter.writeNativeTunnelConfigurationFile(nativeTunnelConfigurationFile, localSocksServer);
    }

    private void startNativePacketEngine() throws IOException {

        nativeEngineOwner.startPacketEngine(nativeTunnelConfigurationFile.getAbsolutePath(), vpnInterfaceDescriptor.getFd());
    }

    public boolean isSessionEngineHealthy() {

        return isLocalSocksProxyHealthy() && nativeEngineOwner.isPacketEngineRunning();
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
    public void cancelSessionNetworkOperations() throws IOException {

        LocalSocksServer ownedProxy = localSocksServer;

        if (ownedProxy != null) {
            ownedProxy.cancelProxyConnections();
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

        try {
            nativeEngineOwner.confirmTerminationBeforeInterfaceRelease();
        } catch (IOException nativeTerminationFailure) {
            closeProxyAndAttachFailure(nativeTerminationFailure);
            throw nativeTerminationFailure;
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
