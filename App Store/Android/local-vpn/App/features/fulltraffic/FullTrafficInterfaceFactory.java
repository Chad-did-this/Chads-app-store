package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;

final class FullTrafficInterfaceFactory {

    private FullTrafficInterfaceFactory() {}

    static ParcelFileDescriptor establishFullTrafficVpnInterface(VpnService vpnService) throws Exception {

        VpnService.Builder vpnInterfaceBuilder = vpnService.new Builder()
            .setSession("Local VPN - full traffic")
            .setMtu(NetworkLimits.VPN_INTERFACE_MAXIMUM_TRANSMISSION_UNIT_BYTES);

        configureVirtualNetworkAddresses(vpnInterfaceBuilder);

        routeAllNetworkTraffic(vpnInterfaceBuilder);

        vpnInterfaceBuilder.addDnsServer(VpnVirtualNetworkAddresses.VIRTUAL_DNS_IPV4_ADDRESS);

        vpnInterfaceBuilder.addDisallowedApplication(vpnService.getPackageName());

        if (VpnService.prepare(vpnService) != null) {
            throw new IOException("VPN permission unavailable");
        }

        ParcelFileDescriptor vpnInterfaceDescriptor = vpnInterfaceBuilder.establish();

        if (vpnInterfaceDescriptor == null) {
            throw new IOException("VPN permission unavailable");
        }

        return vpnInterfaceDescriptor;
    }

    private static void configureVirtualNetworkAddresses(VpnService.Builder vpnInterfaceBuilder) {

        vpnInterfaceBuilder.addAddress(VpnVirtualNetworkAddresses.VPN_IPV4_ADDRESS, VpnVirtualNetworkAddresses.IPV4_HOST_PREFIX_BITS);
        vpnInterfaceBuilder.addAddress(VpnVirtualNetworkAddresses.VPN_IPV6_ADDRESS, VpnVirtualNetworkAddresses.IPV6_HOST_PREFIX_BITS);
    }

    private static void routeAllNetworkTraffic(VpnService.Builder vpnInterfaceBuilder) {

        vpnInterfaceBuilder.addRoute(VpnVirtualNetworkAddresses.ALL_IPV4_DESTINATIONS, VpnVirtualNetworkAddresses.DEFAULT_ROUTE_PREFIX_BITS);
        vpnInterfaceBuilder.addRoute(VpnVirtualNetworkAddresses.ALL_IPV6_DESTINATIONS, VpnVirtualNetworkAddresses.DEFAULT_ROUTE_PREFIX_BITS);
    }
}
