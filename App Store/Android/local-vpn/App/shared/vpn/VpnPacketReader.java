package com.chads.localvpn.vpn;

import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.NetworkLimits;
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

    private static final int NETWORK_PACKET_BUFFER_BYTES = 32768;

    private final Thread packetReaderThread;

    public VpnPacketReader(VpnSessionCancellationToken sessionCancellationToken,
            FileInputStream vpnPacketInput, boolean isAppFirewallMode,
            Executor dnsRequestWorkers, DnsPacketHandler dnsPacketHandler,
            Runnable onPacketReaderFailure) {

        packetReaderThread = new Thread(() -> readIncomingNetworkPackets(
            sessionCancellationToken, vpnPacketInput, isAppFirewallMode,
            dnsRequestWorkers, dnsPacketHandler, onPacketReaderFailure),
            "vpn-reader-" + sessionCancellationToken.sessionGenerationId);
    }

    public void startPacketReaderThread() {

        packetReaderThread.start();
    }

    public boolean isPacketReaderThreadAlive() {

        return packetReaderThread.isAlive();
    }

    @Override
    public void close() throws IOException {

        packetReaderThread.interrupt();

        WorkerShutdownManager.awaitWorkerThreadTermination(packetReaderThread, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
    }

    private void readIncomingNetworkPackets(VpnSessionCancellationToken sessionCancellationToken,
            FileInputStream vpnPacketInput, boolean isAppFirewallMode,
            Executor dnsRequestWorkers, DnsPacketHandler dnsPacketHandler,
            Runnable onPacketReaderFailure) {

        try {

            byte[] networkPacketBuffer = new byte[NETWORK_PACKET_BUFFER_BYTES];

            while (sessionCancellationToken.isActive()) {

                int numberOfPacketBytesRead = vpnPacketInput.read(networkPacketBuffer);

                if (numberOfPacketBytesRead < 0) {
                    break;
                }

                if (numberOfPacketBytesRead == 0) {
                    continue;
                }

                processOrDiscardNetworkPacket(sessionCancellationToken, isAppFirewallMode,
                    dnsRequestWorkers, dnsPacketHandler, networkPacketBuffer,
                    numberOfPacketBytesRead);
            }

        } catch (IOException | RuntimeException packetReadFailure) {

            if (sessionCancellationToken.isActive()) {
                VpnSessionStatistics.recordNetworkFailure(sessionCancellationToken,
                    NetworkFailureReason.CONNECTION_IO_FAILED);
                VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, "ERROR", "VPN interface read failed");
            }

        } finally {

            if (sessionCancellationToken.isActive()) {
                onPacketReaderFailure.run();
            }
        }
    }

    private void processOrDiscardNetworkPacket(VpnSessionCancellationToken sessionCancellationToken,
            boolean isAppFirewallMode, Executor dnsRequestWorkers, DnsPacketHandler dnsPacketHandler,
            byte[] networkPacketBuffer, int numberOfPacketBytesRead) {

        if (isAppFirewallMode) {

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.FIREWALL_PACKET_DROPPED);

            return;
        }

        Ipv4DnsPacket incomingDnsPacket =
            Ipv4DnsPacket.parseIpv4UdpDnsQueryPacket(networkPacketBuffer, numberOfPacketBytesRead);

        if (incomingDnsPacket == null) {

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.UNSUPPORTED_PACKET_DROPPED);

            return;
        }

        submitDnsPacketForProcessing(sessionCancellationToken, dnsRequestWorkers,
            dnsPacketHandler, incomingDnsPacket);
    }

    private void submitDnsPacketForProcessing(VpnSessionCancellationToken sessionCancellationToken,
            Executor dnsRequestWorkers, DnsPacketHandler dnsPacketHandler,
            Ipv4DnsPacket incomingDnsPacket) {

        try {

            long arrivalNanoseconds = System.nanoTime();
            dnsRequestWorkers.execute(() -> dnsPacketHandler.processIncomingDnsPacket(incomingDnsPacket, arrivalNanoseconds));

        } catch (RejectedExecutionException unavailableDnsQueue) {

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_FAILED);
            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUEUE_PACKET_DROPPED);

            VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, "DNS ERROR", "DNS queue unavailable");
        }
    }
}
