package com.chads.localvpn.forward;

import com.chads.localvpn.dns.DnsUdpResponseSizer;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;
import com.chads.localvpn.data.NetworkOutcome;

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
                trafficForwardingPolicy.recordNetworkOutcome(NetworkOutcome.INVALID_UDP_PACKET_DROPPED);
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_INVALID_FRAME);
                return;
            }

            try {
                if (replyWriter.sendSocksUdpReply(destinationEndpoint, udpResponse)) {
                    trafficForwardingPolicy.recordDnsReplyWritten(udpResponse.length);
                }
            } catch (IOException replyFailure) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.UDP_SOCKET_FAILED);
            }
        });
    }
}
