package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsQueryMessage;
import com.chads.localvpn.dns.UpstreamDnsTransport;
import com.chads.localvpn.dns.DomainBlockingRules;
import java.io.Closeable;
import java.io.IOException;

final class DnsForwardingPolicy implements Closeable {

    private final DomainBlockingRules domains;
    private final UpstreamDnsTransport resolver;
    private final NetworkDiagnostics diagnostics;

    DnsForwardingPolicy(DomainBlockingRules domains, UpstreamDnsTransport resolver, NetworkDiagnostics diagnostics) {
        this.domains = domains;
        this.resolver = resolver;
        this.diagnostics = diagnostics;
    }

    byte[] resolve(byte[] request) throws IOException {
        DnsQueryMessage question = DnsQueryMessage.parse(request);

        if (question == null) {
            throw new IOException("Invalid DNS query");
        }

        if (domains.blocks(question.name)) {
            diagnostics.event("DNS BLOCK", question.name);
            return question.failure(request, 3);
        }

        try {
            byte[] response = resolver.resolve(request);
            diagnostics.event("DNS ALLOW", question.name);
            return response;
        } catch (IOException error) {
            diagnostics.event("DNS ERROR", question.name);
            return question.failure(request, 2);
        }
    }

    @Override
    public void close() throws IOException {
        resolver.close();
    }
}
