package com.chads.localvpn.vpn;

import com.chads.localvpn.data.NetworkLimits;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.system.OsConstants;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnOperatingMode;
import java.io.IOException;

public final class VpnInterfaceFactory {
    private VpnInterfaceFactory() {}

    public static ParcelFileDescriptor open(VpnService service, VpnConfiguration config) throws IOException,
            PackageManager.NameNotFoundException {
        VpnService.Builder builder = service.new Builder().setSession("Local VPN")
            .setMtu(NetworkLimits.TUN_MTU).setBlocking(true).addAddress("10.77.0.1", 32);

        if (config.mode == VpnOperatingMode.FIREWALL) {
            int included = 0;
            for (String app : config.apps) {
                if (app.equals(service.getPackageName())) {
                    continue;
                }
                try { builder.addAllowedApplication(app); included++; }
                catch (PackageManager.NameNotFoundException missingSelection) {}
            }
            if (included == 0) {
                throw new IOException("Select at least one installed app");
            }
            builder.addRoute("0.0.0.0", 0).addAddress("fd77::1", 128)
                .addRoute("::", 0).addDnsServer("10.77.0.2");
        } else {
            builder.addRoute("10.77.0.2", 32).addDnsServer("10.77.0.2")
                .allowFamily(OsConstants.AF_INET6).addDisallowedApplication(service.getPackageName());
        }

        ParcelFileDescriptor tun = builder.establish();
        if (tun == null) {
            throw new IOException("VPN permission unavailable");
        }
        return tun;
    }
}
