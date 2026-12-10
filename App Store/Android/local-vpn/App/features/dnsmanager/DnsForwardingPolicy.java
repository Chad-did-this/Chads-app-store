package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsMessage;
import com.chads.localvpn.dns.DnsTransport;
import com.chads.localvpn.dns.DomainRules;
import java.io.Closeable;
import java.io.IOException;

final class DnsForwardingPolicy implements Closeable {

    private final DomainRules domains;
    private final DnsTransport resolver;
    private final NetworkDiagnostics diagnostics;

    DnsForwardingPolicy(DomainRules domains, DnsTransport resolver, NetworkDiagnostics diagnostics) {
        this.domains = domains;
        this.resolver = resolver;
        this.diagnostics = diagnostics;
    }

    byte[] resolve(byte[] request) throws IOException {
        DnsMessage question = DnsMessage.parse(request);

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
