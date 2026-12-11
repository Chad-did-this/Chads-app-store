package com.chads.localvpn.vpn;

import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.VpnProtectedDnsResolver;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.dns.Ipv4DnsPacket;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import java.io.FileOutputStream;
import java.io.IOException;

public final class DnsPacketHandler {

    private static final int MAXIMUM_DNS_REPLY_PAYLOAD_BYTES = 1472;
    private static final int DNS_FLAGS_BYTE_OFFSET = 2;
    private static final int TRUNCATED_DNS_REPLY_FLAG = 2;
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

        if (!sessionCancellationToken.isActive()) {
            return;
        }

        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(incomingDnsPacket.dnsQueryPayload);

        if (parsedDnsQuery == null) {

            recordDnsEvent("DNS ERROR", "Invalid query");

            return;
        }

        byte[] dnsResponseBytes = createDnsResponse(incomingDnsPacket, parsedDnsQuery);

        writeResponseToVpnInterface(incomingDnsPacket, dnsResponseBytes);
    }

    private byte[] createDnsResponse(Ipv4DnsPacket incomingDnsPacket,
            DnsQueryMessage parsedDnsQuery) {

        if (domainBlockingRules.isDomainBlocked(parsedDnsQuery.requestedDomainName)) {

            byte[] blockedDnsResponse = parsedDnsQuery.createDnsFailureResponse(
                incomingDnsPacket.dnsQueryPayload, DNS_NAME_ERROR_RESPONSE_CODE);

            recordDnsEvent("BLOCK", parsedDnsQuery.requestedDomainName);

            return blockedDnsResponse;
        }

        try {

            byte[] dnsResponseBytes = protectedDnsResolver.resolveQueryUsingProtectedDnsTransport(incomingDnsPacket.dnsQueryPayload);

            validateReplyFitsVpnPacket(dnsResponseBytes);

            recordDnsEvent("ALLOW", parsedDnsQuery.requestedDomainName);

            return dnsResponseBytes;

        } catch (IOException dnsFailure) {

            byte[] failureResponse = parsedDnsQuery.createDnsFailureResponse(
                incomingDnsPacket.dnsQueryPayload, DNS_SERVER_FAILURE_RESPONSE_CODE);

            if (sessionCancellationToken.isActive()) {

                recordDnsEvent("DNS ERROR", parsedDnsQuery.requestedDomainName);
            }

            return failureResponse;
        }
    }

    private void validateReplyFitsVpnPacket(byte[] dnsResponseBytes) throws IOException {

        if (dnsResponseBytes.length > MAXIMUM_DNS_REPLY_PAYLOAD_BYTES
                || isTruncatedDnsReply(dnsResponseBytes)) {

            throw new IOException("Large/truncated DNS response");
        }
    }

    private boolean isTruncatedDnsReply(byte[] dnsResponseBytes) {

        return (dnsResponseBytes[DNS_FLAGS_BYTE_OFFSET] & TRUNCATED_DNS_REPLY_FLAG) != 0;
    }

    private void writeResponseToVpnInterface(Ipv4DnsPacket incomingDnsPacket,
            byte[] dnsResponseBytes) {

        synchronized (vpnPacketOutput) {

            if (!sessionCancellationToken.isActive()) {
                return;
            }

            try {

                vpnPacketOutput.write(incomingDnsPacket.createIpv4UdpDnsResponsePacket(dnsResponseBytes));

            } catch (IOException dnsFailure) {

                if (sessionCancellationToken.isActive()) {

                    recordDnsEvent("DNS ERROR", "VPN reply write failed");
                }
            }
        }
    }

    private void recordDnsEvent(String eventType, String eventDetails) {

        VpnSessionStatistics.recordNetworkEventStatistics(sessionCancellationToken, eventType);

        VpnActivityLog.recordActivityLogEvent(sessionCancellationToken, eventType, eventDetails);
    }
}
