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
            .setMtu(NetworkLimits.TUN_MTU);

        configureVirtualNetworkAddresses(vpnInterfaceBuilder);

        routeAllNetworkTraffic(vpnInterfaceBuilder);

        vpnInterfaceBuilder.addDnsServer("10.77.0.2");

        vpnInterfaceBuilder.addDisallowedApplication(vpnService.getPackageName());

        ParcelFileDescriptor vpnInterfaceDescriptor = vpnInterfaceBuilder.establish();

        if (vpnInterfaceDescriptor == null) {
            throw new IOException("VPN permission unavailable");
        }

        return vpnInterfaceDescriptor;
    }

    private static void configureVirtualNetworkAddresses(VpnService.Builder vpnInterfaceBuilder) {

        vpnInterfaceBuilder.addAddress("10.77.0.1", 32);
        vpnInterfaceBuilder.addAddress("fd77::1", 128);
    }

    private static void routeAllNetworkTraffic(VpnService.Builder vpnInterfaceBuilder) {

        vpnInterfaceBuilder.addRoute("0.0.0.0", 0);
        vpnInterfaceBuilder.addRoute("::", 0);
    }
}
