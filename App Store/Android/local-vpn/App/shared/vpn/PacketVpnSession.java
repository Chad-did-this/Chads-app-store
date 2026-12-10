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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class PacketVpnSession implements ManagedVpnSession {
    private final VpnService vpnService;
    private final VpnConfiguration vpnConfiguration;
    private final VpnSessionCancellationToken sessionCancellationToken;
    private final Runnable onPacketReaderFailure;
    private ParcelFileDescriptor vpnInterfaceDescriptor;
    private VpnProtectedDnsResolver protectedDnsResolver;
    private ThreadPoolExecutor dnsRequestWorkers;
    private VpnPacketReader vpnPacketReader;
    private FileInputStream vpnPacketInput;
    private FileOutputStream vpnPacketOutput;

    public PacketVpnSession(VpnService vpnService, VpnConfiguration vpnConfiguration, VpnSessionCancellationToken sessionCancellationToken, Runnable onPacketReaderFailure) {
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

        vpnPacketInput = new ParcelFileDescriptor.AutoCloseInputStream(vpnInterfaceDescriptor.dup());
    }

    private DnsPacketHandler initializeDnsPacketProcessingIfRequired(boolean isAppFirewallMode,
            DomainBlockingRules domainBlockingRules) throws java.io.IOException {

        if (isAppFirewallMode) {
            return null;
        }

        vpnPacketOutput = new ParcelFileDescriptor.AutoCloseOutputStream(vpnInterfaceDescriptor.dup());

        dnsRequestWorkers = new ThreadPoolExecutor(
            NetworkLimits.DNS_WORKERS, NetworkLimits.DNS_WORKERS, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(NetworkLimits.DNS_QUEUE_CAPACITY),
            new ThreadPoolExecutor.AbortPolicy());

        return new DnsPacketHandler(sessionCancellationToken, domainBlockingRules,
            protectedDnsResolver, vpnPacketOutput);
    }

    private void createVpnPacketReader(boolean isAppFirewallMode, DnsPacketHandler dnsPacketHandler) {

        vpnPacketReader = new VpnPacketReader(sessionCancellationToken, vpnPacketInput,
            isAppFirewallMode, dnsRequestWorkers, dnsPacketHandler, onPacketReaderFailure);
    }

    public boolean isSessionEngineHealthy() {

        return vpnPacketReader != null && vpnPacketReader.isPacketReaderThreadAlive();
    }
    public String getSessionDisplayName() {

        return vpnConfiguration.operatingMode.displayLabel;
    }
    public void updateSessionTrafficStatistics() {}

    public void close() throws Exception {

        sessionCancellationToken.cancel();

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();

        closeProtectedDnsResolver(cleanupErrors);

        closeVpnInterfaceDescriptor(cleanupErrors);

        closeVpnPacketInput(cleanupErrors);

        closeVpnPacketOutput(cleanupErrors);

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
