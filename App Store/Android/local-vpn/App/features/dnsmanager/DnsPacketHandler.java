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
    private final VpnSessionCancellationToken token;
    private final DomainBlockingRules rules;
    private final VpnProtectedDnsResolver resolver;
    private final FileOutputStream output;

    public DnsPacketHandler(VpnSessionCancellationToken token, DomainBlockingRules rules, VpnProtectedDnsResolver resolver, FileOutputStream output) {
        this.token = token; this.rules = rules; this.resolver = resolver; this.output = output;
    }

    private void event(String kind, String detail) {
        VpnSessionStatistics.event(token, kind);
        VpnActivityLog.add(token, kind, detail);
    }

    public void handle(Ipv4DnsPacket packet) {
        if (!token.isActive()) return;
        DnsQueryMessage query = DnsQueryMessage.parse(packet.payload);
        if (query == null) { event("DNS ERROR", "Invalid query"); return; }
        byte[] response;

        if (rules.blocks(query.name)) {
            response = query.failure(packet.payload, 3);
            event("BLOCK", query.name);
        } else {
            try {
                response = resolver.resolve(packet.payload);
                if (response.length > 1472 || (response[2] & 2) != 0) throw new IOException("Large/truncated DNS response");
                event("ALLOW", query.name);
            } catch (IOException error) {
                response = query.failure(packet.payload, 2);
                if (token.isActive()) event("DNS ERROR", query.name);
            }
        }

        synchronized (output) {
            if (!token.isActive()) return;
            try { output.write(packet.response(response)); }
            catch (IOException error) { if (token.isActive()) event("DNS ERROR", "VPN reply write failed"); }
        }
    }
}
