package com.chads.localvpn.forward;

import java.io.IOException;

final class UdpDnsReplyHandler {

    private UdpDnsReplyHandler() {}

    static void resolveDnsAndReturnReply(SocksEndpointAddress destinationEndpoint,
            byte[] dnsQueryBytes, TrafficForwardingPolicy trafficForwardingPolicy,
            UdpReplyWriter replyWriter) throws IOException {

        byte[] dnsResponseBytes;

        try {

            dnsResponseBytes = trafficForwardingPolicy.resolveDnsQueryWithBlockingRules(dnsQueryBytes);

        } catch (IOException invalidQuery) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);

            return;
        }

        replyWriter.sendSocksUdpReply(destinationEndpoint, dnsResponseBytes);
    }
}
