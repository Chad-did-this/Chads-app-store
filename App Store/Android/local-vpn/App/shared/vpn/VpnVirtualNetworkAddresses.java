package com.chads.localvpn.vpn;

public final class VpnVirtualNetworkAddresses {

    private VpnVirtualNetworkAddresses() {}

    static final String VPN_IPV4_ADDRESS = "10.77.0.1";
    static final String VPN_IPV6_ADDRESS = "fd77::1";
    private static final byte[] VIRTUAL_DNS_IPV4_ADDRESS_BYTES = {10, 77, 0, 2};
    static final String VIRTUAL_DNS_IPV4_ADDRESS = formatVirtualDnsIpv4Address();

    static final String ALL_IPV4_DESTINATIONS = "0.0.0.0";
    static final String ALL_IPV6_DESTINATIONS = "::";

    static final int IPV4_HOST_PREFIX_BITS = 32;
    static final int IPV6_HOST_PREFIX_BITS = 128;
    static final int DEFAULT_ROUTE_PREFIX_BITS = 0;
    private static String formatVirtualDnsIpv4Address() {

        StringBuilder addressText = new StringBuilder();

        for (byte addressOctet : VIRTUAL_DNS_IPV4_ADDRESS_BYTES) {

            if (addressText.length() > 0) {
                addressText.append('.');
            }

            addressText.append(Byte.toUnsignedInt(addressOctet));
        }

        return addressText.toString();
    }

    public static boolean isVpnInterfaceOrVirtualDnsAddress(java.net.InetAddress address) {

        return address.getHostAddress().equals(VPN_IPV4_ADDRESS)
            || java.util.Arrays.equals(address.getAddress(), VIRTUAL_DNS_IPV4_ADDRESS_BYTES);
    }

    public static boolean matchesVirtualDnsIpv4Address(byte[] packetBytes, int addressStartOffset) {

        for (int addressByteIndex = 0; addressByteIndex < VIRTUAL_DNS_IPV4_ADDRESS_BYTES.length;
                addressByteIndex++) {

            if (packetBytes[addressStartOffset + addressByteIndex]
                    != VIRTUAL_DNS_IPV4_ADDRESS_BYTES[addressByteIndex]) {
                return false;
            }
        }

        return true;
    }
}
