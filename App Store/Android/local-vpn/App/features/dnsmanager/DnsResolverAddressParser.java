package com.chads.localvpn.dns;

import java.io.IOException;
import java.net.InetAddress;

public final class DnsResolverAddressParser {

    private static final int IPV4_ADDRESS_BYTE_COUNT = 4;
    private static final int MAXIMUM_ADDRESS_OCTET_VALUE = 255;

    private DnsResolverAddressParser() {}

    public static InetAddress parseNumericDnsResolverAddress(String resolverAddressText) throws IOException {

        if (!hasNumericIpv4AddressSyntax(resolverAddressText)) {
            throw new IOException("Resolver must be an IPv4 address");
        }
        String[] addressOctetStrings = resolverAddressText.split("\\.");
        byte[] addressOctetBytes = new byte[IPV4_ADDRESS_BYTE_COUNT];
        for (int octetIndex = 0; octetIndex < addressOctetBytes.length; octetIndex++) {
            int octetValue = Integer.parseInt(addressOctetStrings[octetIndex]);
            if (octetValue > MAXIMUM_ADDRESS_OCTET_VALUE) {
                throw new IOException("Invalid resolver IP");
            }
            addressOctetBytes[octetIndex] = (byte) octetValue;
        }
        return InetAddress.getByAddress(addressOctetBytes);
    }

    private static boolean hasNumericIpv4AddressSyntax(String resolverAddressText) {

        return resolverAddressText != null && resolverAddressText.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}");
    }
}
