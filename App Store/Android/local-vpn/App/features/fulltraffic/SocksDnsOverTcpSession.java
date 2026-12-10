package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class SocksDnsOverTcpSession {

    private static final int MINIMUM_DNS_MESSAGE_BYTES = 17;

    private SocksDnsOverTcpSession() {}

    public static void processDnsOverTcpSession(DataInputStream clientDnsInput, DataOutputStream clientDnsOutput, TrafficForwardingPolicy trafficForwardingPolicy) throws IOException {
        while (true) {
            int dnsQueryLength = clientDnsInput.readUnsignedShort();
            if (dnsQueryLength < MINIMUM_DNS_MESSAGE_BYTES) {
                throw new IOException("Invalid DNS message length");
            }

            byte[] dnsQueryBytes = new byte[dnsQueryLength];
            clientDnsInput.readFully(dnsQueryBytes);

            byte[] dnsResponseBytes = trafficForwardingPolicy.resolveDnsQueryWithBlockingRules(dnsQueryBytes);

            clientDnsOutput.writeShort(dnsResponseBytes.length);
            clientDnsOutput.write(dnsResponseBytes);
            clientDnsOutput.flush();
        }
    }
}
