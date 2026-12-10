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
    private final VpnSessionCancellationToken sessionCancellationToken;
    private final DomainBlockingRules domainBlockingRules;
    private final VpnProtectedDnsResolver protectedDnsResolver;
    private final FileOutputStream vpnPacketOutput;

    public DnsPacketHandler(VpnSessionCancellationToken sessionCancellationToken, DomainBlockingRules domainBlockingRules, VpnProtectedDnsResolver protectedDnsResolver, FileOutputStream vpnPacketOutput) {
        this.sessionCancellationToken = sessionCancellationToken;
        this.domainBlockingRules = domainBlockingRules;
        this.protectedDnsResolver = protectedDnsResolver;
        this.vpnPacketOutput = vpnPacketOutput;
    }

    private void recordDnsEvent(String eventType, String eventDetails) {
        VpnSessionStatistics.recordNetworkEventStatistics(sessionCancellationToken, eventType);
        VpnActivityLog.add(sessionCancellationToken, eventType, eventDetails);
    }

    public void handle(Ipv4DnsPacket incomingDnsPacket) {

        if (!sessionCancellationToken.isActive()) {
            return;
        }
        DnsQueryMessage parsedDnsQuery = DnsQueryMessage.parseDnsQuery(incomingDnsPacket.payload);
        if (parsedDnsQuery == null) {
            recordDnsEvent("DNS ERROR", "Invalid query");
            return;
        }

        byte[] dnsResponseBytes;

        if (domainBlockingRules.blocks(parsedDnsQuery.name)) {
            dnsResponseBytes = parsedDnsQuery.createDnsFailureResponse(incomingDnsPacket.payload, 3);
            recordDnsEvent("BLOCK", parsedDnsQuery.name);
        } else {
            try {
                dnsResponseBytes = protectedDnsResolver.resolve(incomingDnsPacket.payload);
                if (dnsResponseBytes.length > 1472 || (dnsResponseBytes[2] & 2) != 0) {
                    throw new IOException("Large/truncated DNS response");
                }
                recordDnsEvent("ALLOW", parsedDnsQuery.name);
            } catch (IOException dnsFailure) {
                dnsResponseBytes = parsedDnsQuery.createDnsFailureResponse(incomingDnsPacket.payload, 2);
                if (sessionCancellationToken.isActive()) {
                    recordDnsEvent("DNS ERROR", parsedDnsQuery.name);
                }
            }
        }

        synchronized (vpnPacketOutput) {
            if (!sessionCancellationToken.isActive()) {
                return;
            }
            try {

                vpnPacketOutput.write(incomingDnsPacket.response(dnsResponseBytes));

            } catch (IOException dnsFailure) {

                if (sessionCancellationToken.isActive()) {
                    recordDnsEvent("DNS ERROR", "VPN reply write failed");
                }
            }
        }
    }
}
