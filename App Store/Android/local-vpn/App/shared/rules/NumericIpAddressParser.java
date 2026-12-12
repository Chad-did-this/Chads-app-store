package com.chads.localvpn.core.rules;

import java.net.InetAddress;
import java.net.UnknownHostException;

public final class NumericIpAddressParser {

    private NumericIpAddressParser() {}

    public static InetAddress parseIpv4Address(String addressText) throws UnknownHostException {

        if (addressText == null || !addressText.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            throw new UnknownHostException("Enter four decimal IPv4 octets");
        }

        String[] octets = addressText.split("\\.");
        byte[] addressBytes = new byte[4];

        for (int index = 0; index < addressBytes.length; index++) {
            int octet = Integer.parseInt(octets[index]);

            if (octet > 255) {
                throw new UnknownHostException("IPv4 octets must be between 0 and 255");
            }

            addressBytes[index] = (byte) octet;
        }

        return InetAddress.getByAddress(addressBytes);
    }

    public static InetAddress parseNumericIpAddress(String addressText) throws UnknownHostException {

        if (addressText != null && addressText.contains(":") && addressText.matches("[0-9a-fA-F:]+")) {
            return InetAddress.getByName(addressText);
        }

        return parseIpv4Address(addressText);
    }
}
