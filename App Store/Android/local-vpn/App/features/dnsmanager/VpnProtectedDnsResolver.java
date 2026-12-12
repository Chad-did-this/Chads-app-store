package com.chads.localvpn.dns;

import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.CompletableFuture;
import android.net.VpnService;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.IOException;
import com.chads.localvpn.data.DnsTrafficObserver;
import java.net.DatagramSocket;
import java.net.Socket;

public final class VpnProtectedDnsResolver implements AsyncResourceCleanup {

    private final UpstreamDnsTransport upstreamDnsTransport;

    public VpnProtectedDnsResolver(VpnService vpnService, String dnsResolverAddress) throws IOException {

        this(vpnService, dnsResolverAddress, new DnsTrafficObserver() {});
    }

    public VpnProtectedDnsResolver(VpnService vpnService, String dnsResolverAddress, DnsTrafficObserver observer) throws IOException {

        upstreamDnsTransport = new UpstreamDnsTransport(dnsResolverAddress, createVpnSocketProtection(vpnService), observer);
    }

    private SocketProtection createVpnSocketProtection(VpnService vpnService) {

        return new SocketProtection() {
            @Override
            public boolean protectSocketFromVpnRouting(Socket socket) {

                return vpnService.protect(socket);
            }

            @Override
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) {

                return vpnService.protect(socket);
            }
        };
    }

    public byte[] resolveQueryUsingProtectedDnsTransport(byte[] dnsQueryBytes) throws IOException {

        return upstreamDnsTransport.resolveQueryUsingUpstreamDnsServer(dnsQueryBytes);
    }

    public byte[] resolveQueryUsingProtectedDnsTransport(byte[] dnsQueryBytes, int remainingBudgetMilliseconds) throws IOException {

        return upstreamDnsTransport.resolveQueryUsingUpstreamDnsServer(dnsQueryBytes, remainingBudgetMilliseconds);
    }

    public long getUpstreamQueryPayloadBytes() {

        return upstreamDnsTransport.getUpstreamQueryPayloadBytes();
    }

    public long getUpstreamResponsePayloadBytes() {

        return upstreamDnsTransport.getUpstreamResponsePayloadBytes();
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        return upstreamDnsTransport.requestResourceCleanup();
    }

    public void close() throws IOException {

        upstreamDnsTransport.close();
    }
}
