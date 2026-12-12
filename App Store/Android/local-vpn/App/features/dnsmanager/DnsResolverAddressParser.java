package com.chads.localvpn.dns;

import com.chads.localvpn.core.rules.NumericIpAddressParser;
import com.chads.localvpn.vpn.VpnVirtualNetworkAddresses;
import java.io.IOException;
import java.net.InetAddress;

public final class DnsResolverAddressParser {

    private DnsResolverAddressParser() {}

    public static InetAddress parseNumericDnsResolverAddress(String resolverAddressText) throws IOException {

        InetAddress resolverAddress = NumericIpAddressParser.parseIpv4Address(resolverAddressText);
        int firstOctet = Byte.toUnsignedInt(resolverAddress.getAddress()[0]);

        if (firstOctet == 0 || firstOctet >= 224 || resolverAddress.isAnyLocalAddress()
                || VpnVirtualNetworkAddresses.isVpnInterfaceOrVirtualDnsAddress(resolverAddress)) {
            throw new IOException("Use a unicast IPv4 resolver outside Local VPN's own addresses");
        }

        return resolverAddress;
    }
}
