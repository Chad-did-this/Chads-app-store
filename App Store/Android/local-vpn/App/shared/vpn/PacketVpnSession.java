package com.chads.localvpn.vpn;

import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.DnsTrafficObserver;
import com.chads.localvpn.data.DnsPayloadDirection;
import com.chads.localvpn.data.NetworkLimits;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.dns.VpnProtectedDnsResolver;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import java.io.IOException;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.ThreadPoolExecutor;

public final class PacketVpnSession implements ManagedVpnSession {

    private final SessionResourceRegistry sessionCleanupResources = new SessionResourceRegistry();
    private final VpnService vpnService;
    private final VpnConfiguration vpnConfiguration;
    private final VpnSessionCancellationToken sessionCancellationToken;
    private final Runnable onPacketReaderFailure;
    private ParcelFileDescriptor vpnInterfaceDescriptor;
    private volatile VpnProtectedDnsResolver protectedDnsResolver;
    private ThreadPoolExecutor dnsRequestWorkers;
    private VpnPacketReader vpnPacketReader;
    private DnsPacketHandler dnsPacketHandler;
    private ParcelFileDescriptor pendingPacketInputDescriptor;
    private ParcelFileDescriptor pendingPacketOutputDescriptor;
    private FileInputStream vpnPacketInput;
    private FileOutputStream vpnPacketOutput;

    public PacketVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration,
        VpnSessionCancellationToken sessionCancellationToken, Runnable onPacketReaderFailure) throws IOException {

        this.vpnService = vpnService;
        this.vpnConfiguration = vpnConfiguration;
        this.sessionCancellationToken = sessionCancellationToken;
        this.onPacketReaderFailure = onPacketReaderFailure;

        sessionCleanupResources.registerOwnedSessionResource(this::closeProtectedDnsResolver);
        sessionCleanupResources.registerOwnedSessionResource(this::closeVpnInterfaceDescriptor);
        sessionCleanupResources.registerOwnedSessionResource(this::closeVpnPacketInput);
        sessionCleanupResources.registerOwnedSessionResource(this::closeVpnPacketOutput);
        sessionCleanupResources.registerOwnedSessionResource(this::closePendingPacketInputDescriptor);
        sessionCleanupResources.registerOwnedSessionResource(this::closePendingPacketOutputDescriptor);
        sessionCleanupResources.registerOwnedSessionResource(this::closeVpnPacketReader);
        sessionCleanupResources.registerOwnedSessionResource(this::stopDnsRequestWorkers);
    }

    @Override
    public void startSessionEngine() throws Exception {

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        boolean isAppFirewallMode = vpnConfiguration.operatingMode == VpnOperatingMode.FIREWALL;

        DomainBlockingRules domainBlockingRules = new DomainBlockingRules(vpnConfiguration.domainBlockingRulesText);

        initializeDnsResolverIfRequired(isAppFirewallMode);

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        vpnInterfaceDescriptor = VpnInterfaceFactory.establishPacketVpnInterface(vpnService, vpnConfiguration);

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        openVpnPacketInput();

        dnsPacketHandler = initializeDnsPacketProcessingIfRequired(isAppFirewallMode, domainBlockingRules);

        createVpnPacketReader(isAppFirewallMode, dnsPacketHandler);

        if (sessionCancellationToken.isActive()) {

            vpnPacketReader.startPacketReaderThread();
        }
    }

    private void initializeDnsResolverIfRequired(boolean isAppFirewallMode) throws java.io.IOException {

        if (!isAppFirewallMode) {

            protectedDnsResolver = new VpnProtectedDnsResolver(vpnService, vpnConfiguration.dnsResolverAddress,
                new DnsTrafficObserver() {
                    @Override
                    public void recordDnsPayloadBytes(DnsPayloadDirection direction, int bytes) {

                        VpnSessionStatistics.recordDnsPayloadBytes(sessionCancellationToken, direction, bytes);
                    }
                });
        }
    }

    private void openVpnPacketInput() throws java.io.IOException {

        pendingPacketInputDescriptor = vpnInterfaceDescriptor.dup();
        vpnPacketInput = new ParcelFileDescriptor.AutoCloseInputStream(pendingPacketInputDescriptor);
        pendingPacketInputDescriptor = null;
    }

    private DnsPacketHandler initializeDnsPacketProcessingIfRequired(boolean isAppFirewallMode,
            DomainBlockingRules domainBlockingRules) throws java.io.IOException {

        if (isAppFirewallMode) {
            return null;
        }

        pendingPacketOutputDescriptor = vpnInterfaceDescriptor.dup();
        vpnPacketOutput = new ParcelFileDescriptor.AutoCloseOutputStream(pendingPacketOutputDescriptor);
        pendingPacketOutputDescriptor = null;

        dnsRequestWorkers = DnsRequestWorkerFactory.createDnsRequestWorkers();

        return new DnsPacketHandler(sessionCancellationToken, domainBlockingRules,
            protectedDnsResolver, vpnPacketOutput);
    }

    private void createVpnPacketReader(boolean isAppFirewallMode, DnsPacketHandler dnsPacketHandler) {

        vpnPacketReader = new VpnPacketReader(sessionCancellationToken, vpnPacketInput,
            isAppFirewallMode, dnsRequestWorkers, dnsPacketHandler, onPacketReaderFailure);
    }

    @Override
    public boolean isSessionEngineHealthy() {

        return vpnPacketReader != null && vpnPacketReader.isPacketReaderThreadAlive();
    }

    @Override
    public String getSessionDisplayName() {

        return vpnConfiguration.operatingMode.displayLabel;
    }

    @Override
    public void updateSessionTrafficStatistics() {}

    @Override
    public void cancelSessionNetworkOperations() throws java.io.IOException {

        VpnProtectedDnsResolver ownedResolver = protectedDnsResolver;

        if (ownedResolver != null) {
            ownedResolver.close();
        }
    }

    @Override
    public void close() throws IOException {

        VpnSessionStatistics.markStatisticsStopping(sessionCancellationToken);
        sessionCancellationToken.cancel();

        try {
            sessionCleanupResources.close();

            if (protectedDnsResolver != null) {
                VpnSessionStatistics.updateFinalDnsPayloadTotals(sessionCancellationToken,
                    protectedDnsResolver.getUpstreamQueryPayloadBytes(), protectedDnsResolver.getUpstreamResponsePayloadBytes());
                protectedDnsResolver = null;
            }

            if (dnsPacketHandler != null) {
                VpnSessionStatistics.updateFinalDnsReplyTotals(sessionCancellationToken,
                    dnsPacketHandler.getWrittenDnsReplyCount(), dnsPacketHandler.getWrittenDnsReplyPayloadBytes());
                dnsPacketHandler = null;
            }

            VpnSessionStatistics.markStatisticsFinal(sessionCancellationToken);
        } catch (IOException | RuntimeException | LinkageError incompleteCleanup) {
            VpnSessionStatistics.markStatisticsIncomplete(sessionCancellationToken);
            throw incompleteCleanup;
        }
    }

    private void closeProtectedDnsResolver() throws IOException {

        if (protectedDnsResolver != null) {
            protectedDnsResolver.close();
        }
    }

    private void closeVpnInterfaceDescriptor() throws IOException {

        if (vpnInterfaceDescriptor != null) {
            vpnInterfaceDescriptor.close();
            vpnInterfaceDescriptor = null;
        }
    }

    private void closeVpnPacketInput() throws IOException {

        if (vpnPacketInput != null) {
            vpnPacketInput.close();
            vpnPacketInput = null;
        }
    }

    private void closeVpnPacketOutput() throws IOException {

        if (vpnPacketOutput != null) {
            vpnPacketOutput.close();
            vpnPacketOutput = null;
        }
    }

    private void closePendingPacketInputDescriptor() throws IOException {

        if (pendingPacketInputDescriptor != null) {
            pendingPacketInputDescriptor.close();
            pendingPacketInputDescriptor = null;
        }
    }

    private void closePendingPacketOutputDescriptor() throws IOException {

        if (pendingPacketOutputDescriptor != null) {
            pendingPacketOutputDescriptor.close();
            pendingPacketOutputDescriptor = null;
        }
    }

    private void closeVpnPacketReader() throws IOException {

        if (vpnPacketReader != null) {
            vpnPacketReader.close();
            vpnPacketReader = null;
        }
    }

    private void stopDnsRequestWorkers() throws IOException {

        if (dnsRequestWorkers != null) {
            WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(dnsRequestWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
            dnsRequestWorkers = null;
        }
    }
}
