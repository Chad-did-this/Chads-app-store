package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsUdpResponseSizer;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;

final class UdpDnsReplyHandler {

    private UdpDnsReplyHandler() {}

    static void resolveDnsAndReturnReply(SocksEndpointAddress destinationEndpoint,
            byte[] dnsQueryBytes, TrafficForwardingPolicy trafficForwardingPolicy,
            UdpReplyWriter replyWriter) throws IOException {

        trafficForwardingPolicy.submitDnsQueryWithBlockingRules(dnsQueryBytes, dnsResponseBytes -> {
            byte[] udpResponse;

            try {
                udpResponse = DnsUdpResponseSizer.limitResponseToClientBudget(
                    dnsQueryBytes, dnsResponseBytes, NetworkLimits.DNS_UDP_MAXIMUM_REPLY_BYTES);
            } catch (IOException malformedDnsMessage) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);
                return;
            }

            try {
                replyWriter.sendSocksUdpReply(destinationEndpoint, udpResponse);
            } catch (IOException replyFailure) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_SOCKET_FAILED);
            }
        });
    }
}
