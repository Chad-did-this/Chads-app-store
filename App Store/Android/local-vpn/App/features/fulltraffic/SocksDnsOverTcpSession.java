package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class SocksDnsOverTcpSession {
    private SocksDnsOverTcpSession() {}

    public static void run(DataInputStream input, DataOutputStream output, TrafficForwardingPolicy policy) throws IOException {
        while (true) {
            int size = input.readUnsignedShort();
            if (size < 17) {
                throw new IOException("Invalid DNS message length");
            }
            byte[] request = new byte[size];
            input.readFully(request);
            byte[] response = policy.resolveDnsQueryWithBlockingRules(request);
            output.writeShort(response.length);
            output.write(response);
            output.flush();
        }
    }
}
