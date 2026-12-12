package com.chads.localvpn.vpn;

import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.DnsUdpResponseSizer;
import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.DnsPayloadDirection;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import com.chads.localvpn.dns.VpnProtectedDnsResolver;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.FileOutputStream;
import java.io.IOException;

public final class DnsPacketHandler {

    private final AtomicLong writtenDnsReplyCount = new AtomicLong();
    private final AtomicLong writtenDnsReplyPayloadBytes = new AtomicLong();

    private static final int DNS_NAME_ERROR_RESPONSE_CODE = 3;
    private static final int DNS_SERVER_FAILURE_RESPONSE_CODE = 2;

    private final VpnSessionCancellationToken sessionCancellationToken;
    private final DomainBlockingRules domainBlockingRules;
    private final VpnProtectedDnsResolver protectedDnsResolver;
    private final FileOutputStream vpnPacketOutput;

    public DnsPacketHandler(VpnSessionCancellationToken sessionCancellationToken, DomainBlockingRules domainBlockingRules,
        VpnProtectedDnsResolver protectedDnsResolver, FileOutputStream vpnPacketOutput) {

        this.sessionCancellationToken = sessionCancellationToken;
        this.domainBlockingRules = domainBlockingRules;
        this.protectedDnsResolver = protectedDnsResolver;
        this.vpnPacketOutput = vpnPacketOutput;
    }

    public void processIncomingDnsPacket(Ipv4DnsPacket incomingDnsPacket) {

        processIncomingDnsPacket(incomingDnsPacket, System.nanoTime());
    }

    public void processIncomingDnsPacket(Ipv4DnsPacket incomingDnsPacket, long arrivalNanoseconds) {

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(incomingDnsPacket.dnsQueryPayload);

        if (parsedDnsQuery == null) {

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_FAILED);
            recordDnsEvent("DNS ERROR", "Invalid query");

            return;
        }

        long remainingNanoseconds = TimeUnit.MILLISECONDS.toNanos(NetworkLimits.DNS_QUERY_TIMEOUT_MS)
            - (System.nanoTime() - arrivalNanoseconds);

        byte[] dnsResponseBytes;

        if (remainingNanoseconds <= 0) {
            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_FAILED);
            recordDnsEvent("DNS ERROR", "DNS arrival deadline expired in queue");
            dnsResponseBytes = createLocalDnsReply(parsedDnsQuery, incomingDnsPacket.dnsQueryPayload,
                DNS_SERVER_FAILURE_RESPONSE_CODE);
        } else {
            int remainingMilliseconds = (int) (1 + (remainingNanoseconds - 1) / TimeUnit.MILLISECONDS.toNanos(1));
            dnsResponseBytes = createDnsResponse(incomingDnsPacket, parsedDnsQuery, remainingMilliseconds);
        }

        writeResponseToVpnInterface(incomingDnsPacket, dnsResponseBytes);
    }

    private byte[] createDnsResponse(Ipv4DnsPacket incomingDnsPacket,
            DnsQueryMessage parsedDnsQuery, int remainingBudgetMilliseconds) {

        if (domainBlockingRules.isDomainBlocked(parsedDnsQuery.requestedDomainName)) {

            byte[] blockedDnsResponse = createLocalDnsReply(parsedDnsQuery,
                incomingDnsPacket.dnsQueryPayload, DNS_NAME_ERROR_RESPONSE_CODE);

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_BLOCKED);
            recordDnsEvent("BLOCK", parsedDnsQuery.requestedDomainName);

            return blockedDnsResponse;
        }

        try {

            byte[] dnsResponseBytes = protectedDnsResolver.resolveQueryUsingProtectedDnsTransport(
                incomingDnsPacket.dnsQueryPayload, remainingBudgetMilliseconds);

            dnsResponseBytes = DnsUdpResponseSizer.limitResponseToClientBudget(incomingDnsPacket.dnsQueryPayload,
                dnsResponseBytes, NetworkLimits.DNS_UDP_MAXIMUM_REPLY_BYTES);

            VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_ALLOWED);
            recordDnsEvent("ALLOW", parsedDnsQuery.requestedDomainName);

            return dnsResponseBytes;

        } catch (IOException dnsFailure) {

            byte[] failureResponse = createLocalDnsReply(parsedDnsQuery,
                incomingDnsPacket.dnsQueryPayload, DNS_SERVER_FAILURE_RESPONSE_CODE);

            if (sessionCancellationToken.isActive()) {

                VpnSessionStatistics.recordNetworkOutcome(sessionCancellationToken, NetworkOutcome.DNS_QUERY_FAILED);
                recordDnsEvent("DNS ERROR", parsedDnsQuery.requestedDomainName);
            }

            return failureResponse;
        }
    }

    private void writeResponseToVpnInterface(Ipv4DnsPacket incomingDnsPacket,
            byte[] dnsResponseBytes) {

        synchronized (vpnPacketOutput) {

            if (!sessionCancellationToken.isActive()) {
                return;
            }

            try {

                vpnPacketOutput.write(incomingDnsPacket.createIpv4UdpDnsResponsePacket(dnsResponseBytes));
                writtenDnsReplyCount.incrementAndGet();
                writtenDnsReplyPayloadBytes.addAndGet(dnsResponseBytes.length);
                VpnSessionStatistics.recordDnsReplyWritten(sessionCancellationToken, dnsResponseBytes.length);

            } catch (IOException dnsFailure) {

                if (sessionCancellationToken.isActive()) {

                    VpnSessionStatistics.recordNetworkFailure(sessionCancellationToken,
                        NetworkFailureReason.CONNECTION_IO_FAILED);
                    recordDnsEvent("DNS ERROR", "VPN reply write failed");
                }
            }
        }
    }

    public long getWrittenDnsReplyCount() {

        return writtenDnsReplyCount.get();
    }

    public long getWrittenDnsReplyPayloadBytes() {

        return writtenDnsReplyPayloadBytes.get();
    }

    private byte[] createLocalDnsReply(DnsQueryMessage query, byte[] queryBytes, int responseCode) {

        byte[] response = query.createDnsFailureResponse(queryBytes, responseCode);
        VpnSessionStatistics.recordDnsPayloadBytes(sessionCancellationToken, DnsPayloadDirection.LOCAL_REPLY_GENERATED, response.length);
        return response;
    }

    private void recordDnsEvent(String eventType, String eventDetails) {

        VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, eventType, eventDetails);
    }
}
