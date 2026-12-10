package com.chads.localvpn.vpn;

final class VpnVirtualNetworkAddresses {

    private VpnVirtualNetworkAddresses() {}

    static final String VPN_IPV4_ADDRESS = "10.77.0.1";
    static final String VPN_IPV6_ADDRESS = "fd77::1";
    static final String VIRTUAL_DNS_IPV4_ADDRESS = "10.77.0.2";

    static final String ALL_IPV4_DESTINATIONS = "0.0.0.0";
    static final String ALL_IPV6_DESTINATIONS = "::";

    static final int IPV4_HOST_PREFIX_BITS = 32;
    static final int IPV6_HOST_PREFIX_BITS = 128;
    static final int DEFAULT_ROUTE_PREFIX_BITS = 0;
}
