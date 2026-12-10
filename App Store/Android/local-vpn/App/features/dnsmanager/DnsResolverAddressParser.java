package com.chads.localvpn.dns;

import java.io.IOException;
import java.net.InetAddress;

public final class DnsResolverAddressParser {
    private DnsResolverAddressParser() {}

    public static InetAddress parseNumericDnsResolverAddress(String resolverAddressText) throws IOException {
        if (resolverAddressText == null || !resolverAddressText.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            throw new IOException("Resolver must be an IPv4 address");
        }
        String[] addressOctetStrings = resolverAddressText.split("\\.");
        byte[] addressOctetBytes = new byte[4];
        for (int octetIndex = 0; octetIndex < addressOctetBytes.length; octetIndex++) {
            int octetValue = Integer.parseInt(addressOctetStrings[octetIndex]);
            if (octetValue > 255) {
                throw new IOException("Invalid resolver IP");
            }
            addressOctetBytes[octetIndex] = (byte) octetValue;
        }
        return InetAddress.getByAddress(addressOctetBytes);
    }
}
