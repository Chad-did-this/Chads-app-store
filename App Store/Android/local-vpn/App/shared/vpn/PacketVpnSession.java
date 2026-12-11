package com.chads.localvpn.vpn;

import com.chads.localvpn.data.NetworkLimits;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.dns.VpnProtectedDnsResolver;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.core.resources.ResourceCleanupErrorCollector;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.concurrent.ThreadPoolExecutor;

public final class PacketVpnSession implements ManagedVpnSession {

    private final VpnService vpnService;
    private final VpnConfiguration vpnConfiguration;
    private final VpnSessionCancellationToken sessionCancellationToken;
    private final Runnable onPacketReaderFailure;
    private ParcelFileDescriptor vpnInterfaceDescriptor;
    private volatile VpnProtectedDnsResolver protectedDnsResolver;
    private ThreadPoolExecutor dnsRequestWorkers;
    private VpnPacketReader vpnPacketReader;
    private ParcelFileDescriptor pendingPacketInputDescriptor;
    private ParcelFileDescriptor pendingPacketOutputDescriptor;
    private FileInputStream vpnPacketInput;
    private FileOutputStream vpnPacketOutput;

    public PacketVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration,
        VpnSessionCancellationToken sessionCancellationToken, Runnable onPacketReaderFailure) {

        this.vpnService = vpnService;
        this.vpnConfiguration = vpnConfiguration;
        this.sessionCancellationToken = sessionCancellationToken;
        this.onPacketReaderFailure = onPacketReaderFailure;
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

        DnsPacketHandler dnsPacketHandler =
            initializeDnsPacketProcessingIfRequired(isAppFirewallMode, domainBlockingRules);

        createVpnPacketReader(isAppFirewallMode, dnsPacketHandler);

        if (sessionCancellationToken.isActive()) {

            vpnPacketReader.startPacketReaderThread();
        }
    }

    private void initializeDnsResolverIfRequired(boolean isAppFirewallMode) throws java.io.IOException {

        if (!isAppFirewallMode) {

            protectedDnsResolver = new VpnProtectedDnsResolver(vpnService, vpnConfiguration.dnsResolverAddress);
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
    public void close() throws Exception {

        sessionCancellationToken.cancel();

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();

        closeProtectedDnsResolver(cleanupErrors);

        closeVpnInterfaceDescriptor(cleanupErrors);

        closeVpnPacketInput(cleanupErrors);

        closeVpnPacketOutput(cleanupErrors);

        closeUntransferredPacketDescriptors(cleanupErrors);

        closeVpnPacketReader(cleanupErrors);

        stopDnsRequestWorkers(cleanupErrors);

        cleanupErrors.throwCollectedCleanupErrors();
    }

    private void closeProtectedDnsResolver(ResourceCleanupErrorCollector cleanupErrors) {

        if (protectedDnsResolver != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                protectedDnsResolver.close();
                protectedDnsResolver = null;
            });
        }

    }

    private void closeVpnInterfaceDescriptor(ResourceCleanupErrorCollector cleanupErrors) {

        if (vpnInterfaceDescriptor != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                vpnInterfaceDescriptor.close();
                vpnInterfaceDescriptor = null;
            });
        }

    }

    private void closeVpnPacketInput(ResourceCleanupErrorCollector cleanupErrors) {

        if (vpnPacketInput != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                vpnPacketInput.close();
                vpnPacketInput = null;
            });
        }

    }

    private void closeVpnPacketOutput(ResourceCleanupErrorCollector cleanupErrors) {

        if (vpnPacketOutput != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                vpnPacketOutput.close();
                vpnPacketOutput = null;
            });
        }

    }

    private void closeUntransferredPacketDescriptors(ResourceCleanupErrorCollector cleanupErrors) {

        if (pendingPacketInputDescriptor != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                pendingPacketInputDescriptor.close();
                pendingPacketInputDescriptor = null;
            });
        }

        if (pendingPacketOutputDescriptor != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                pendingPacketOutputDescriptor.close();
                pendingPacketOutputDescriptor = null;
            });
        }
    }

    private void closeVpnPacketReader(ResourceCleanupErrorCollector cleanupErrors) {

        if (vpnPacketReader != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                vpnPacketReader.close();
                vpnPacketReader = null;
            });
        }

    }

    private void stopDnsRequestWorkers(ResourceCleanupErrorCollector cleanupErrors) {

        if (dnsRequestWorkers != null) {
            cleanupErrors.attemptResourceCleanup(() -> {
                WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(dnsRequestWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
                dnsRequestWorkers = null;
            });
        }

    }
}
