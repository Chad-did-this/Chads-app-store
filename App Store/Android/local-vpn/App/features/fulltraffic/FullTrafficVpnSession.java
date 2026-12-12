package com.chads.localvpn.vpn;

import java.util.concurrent.atomic.AtomicLong;

import com.chads.localvpn.forward.NetworkFailureReason;

import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.data.NetworkOutcome;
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
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.ResourceReleaseOperation;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import hev.htproxy.TProxyService;
import java.io.File;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;

public final class FullTrafficVpnSession implements ManagedVpnSession {

    private final AtomicLong writtenDnsReplyCount = new AtomicLong();
    private final AtomicLong writtenDnsReplyPayloadBytes = new AtomicLong();

    private final SessionResourceRegistry proxyCleanupResources = new SessionResourceRegistry();
    private final SessionResourceRegistry interfaceCleanupResources = new SessionResourceRegistry();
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

    public FullTrafficVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration,
            VpnSessionCancellationToken sessionCancellationToken) throws IOException {

        this.vpnService = vpnService;
        this.vpnConfiguration = vpnConfiguration;
        this.sessionCancellationToken = sessionCancellationToken;

        proxyCleanupResources.registerOwnedSessionResource(this::closeProxyAndRecordFinalStatistics);
        interfaceCleanupResources.registerOwnedSessionResource(this::closeVpnInterface);
        interfaceCleanupResources.registerOwnedSessionResource(this::deleteTemporaryNativeConfiguration);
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
            socketProtection, new TrafficForwardingPolicy.NetworkEventListener() {
                @Override
                public void recordNetworkEvent(String eventType, String eventDetails) {

                    VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, eventType, eventDetails);
                }

                @Override
                public void recordNetworkFailureOccurrence(NetworkFailureReason reason) {

                    VpnSessionStatistics.recordNetworkFailure(sessionCancellationToken, reason);
                }

                @Override
                public void recordNetworkOutcome(NetworkOutcome outcome) {

                    VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, outcome);
                }

                @Override
                public void recordDnsReplyWritten(int payloadBytes) {

                    writtenDnsReplyCount.incrementAndGet();
                    writtenDnsReplyPayloadBytes.addAndGet(payloadBytes);
                    VpnSessionStatistics.recordDnsReplyWritten(sessionCancellationToken, payloadBytes);
                }

                @Override
                public void recordDnsPayloadBytes(DnsPayloadDirection direction, int bytes) {

                    VpnSessionStatistics.recordDnsPayloadBytes(sessionCancellationToken, direction, bytes);
                }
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
    public void close() throws IOException {

        VpnSessionStatistics.markStatisticsStopping(sessionCancellationToken);
        sessionCancellationToken.cancel();

        try {
            closeOwnedSessionResources();
            VpnSessionStatistics.markStatisticsFinal(sessionCancellationToken);
        } catch (IOException | RuntimeException | LinkageError incompleteCleanup) {
            VpnSessionStatistics.markStatisticsIncomplete(sessionCancellationToken);
            throw incompleteCleanup;
        }
    }

    private void closeOwnedSessionResources() throws IOException {

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();
        List<CompletableFuture<Void>> independentCleanupResults = new ArrayList<>();
        LocalSocksServer ownedProxy = localSocksServer;

        if (ownedProxy != null) {
            independentCleanupResults.add(ownedProxy.requestProxyConnectionCancellation());
        }

        independentCleanupResults.add(proxyCleanupResources.requestResourceCleanup());

        try {
            independentCleanupResults.add(nativeEngineOwner.requestCleanupAfterConfirmedTermination(interfaceCleanupResources));
        } catch (Exception | LinkageError nativeTerminationFailure) {
            cleanupErrors.recordCleanupFailure(nativeTerminationFailure);
        }

        cleanupErrors.attemptResourceCleanup(() -> ResourceReleaseOperation.awaitReleaseCompletion(
            ResourceReleaseOperation.combineReleaseResults(independentCleanupResults), NetworkLimits.WORKER_STOP_TIMEOUT_MS));

        cleanupErrors.throwCollectedCleanupErrors();
    }

    private void closeProxyAndRecordFinalStatistics() throws IOException {

        LocalSocksServer ownedProxy = localSocksServer;

        if (ownedProxy != null) {
            ownedProxy.close();

            VpnSessionStatistics.updateTransferredByteTotals(sessionCancellationToken,
                ownedProxy.forwardedSentByteCount.get(), ownedProxy.forwardedReceivedByteCount.get(), true);

            VpnSessionStatistics.updateFinalDnsPayloadTotals(sessionCancellationToken,
                ownedProxy.getUpstreamQueryPayloadBytes(), ownedProxy.getUpstreamResponsePayloadBytes());

            VpnSessionStatistics.updateFinalDnsReplyTotals(sessionCancellationToken,
                writtenDnsReplyCount.get(), writtenDnsReplyPayloadBytes.get());

            localSocksServer = null;
        }
    }

    private void closeVpnInterface() throws IOException {

        if (vpnInterfaceDescriptor != null) {
            vpnInterfaceDescriptor.close();
            vpnInterfaceDescriptor = null;
        }
    }

    private void deleteTemporaryNativeConfiguration() throws IOException {

        if (nativeTunnelConfigurationFile != null) {
            if (nativeTunnelConfigurationFile.exists() && !nativeTunnelConfigurationFile.delete()) {
                throw new IOException("Temporary configuration deletion failed");
            }

            nativeTunnelConfigurationFile = null;
        }
    }
}
