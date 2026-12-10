package com.chads.localvpn.vpn;

import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;

final class FullTrafficInterfaceFactory {

    private FullTrafficInterfaceFactory() {}

    static ParcelFileDescriptor open(VpnService service) throws Exception {
        ParcelFileDescriptor tun = service.new Builder().setSession("Local VPN - full traffic").setMtu(NetworkLimits.TUN_MTU)
            .addAddress("10.77.0.1", 32).addAddress("fd77::1", 128)
            .addRoute("0.0.0.0", 0).addRoute("::", 0).addDnsServer("10.77.0.2")
            .addDisallowedApplication(service.getPackageName()).establish();
        if (tun == null) {
            throw new IOException("VPN permission unavailable");
        }
        return tun;
    }
}
