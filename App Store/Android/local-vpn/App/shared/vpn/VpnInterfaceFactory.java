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

    public static ParcelFileDescriptor establishPacketVpnInterface(VpnService vpnService, VpnConfiguration vpnConfiguration) throws IOException,
            PackageManager.NameNotFoundException {
        VpnService.Builder vpnInterfaceBuilder = vpnService.new Builder().setSession("Local VPN")
            .setMtu(NetworkLimits.TUN_MTU).setBlocking(true).addAddress("10.77.0.1", 32);

        if (vpnConfiguration.operatingMode == VpnOperatingMode.FIREWALL) {

            configureAppFirewallInterface(vpnService, vpnConfiguration, vpnInterfaceBuilder);

        } else {

            configureDnsFilterInterface(vpnService, vpnInterfaceBuilder);
        }

        ParcelFileDescriptor vpnInterfaceDescriptor = vpnInterfaceBuilder.establish();
        if (vpnInterfaceDescriptor == null) {
            throw new IOException("VPN permission unavailable");
        }
        return vpnInterfaceDescriptor;
    }

    private static void configureAppFirewallInterface(VpnService vpnService,
            VpnConfiguration vpnConfiguration, VpnService.Builder vpnInterfaceBuilder) throws IOException {

        int numberOfIncludedApplications = 0;
        for (String selectedApplicationPackage : vpnConfiguration.blockedApplicationPackages) {
            if (selectedApplicationPackage.equals(vpnService.getPackageName())) {
                continue;
            }
            try {

                vpnInterfaceBuilder.addAllowedApplication(selectedApplicationPackage);

                numberOfIncludedApplications++;

            } catch (PackageManager.NameNotFoundException missingSelection) {
            }
        }
        if (numberOfIncludedApplications == 0) {
            throw new IOException("Select at least one installed app");
        }
        vpnInterfaceBuilder.addRoute("0.0.0.0", 0).addAddress("fd77::1", 128)
            .addRoute("::", 0).addDnsServer("10.77.0.2");
    }

    private static void configureDnsFilterInterface(VpnService vpnService,
            VpnService.Builder vpnInterfaceBuilder) throws PackageManager.NameNotFoundException {

        vpnInterfaceBuilder.addRoute("10.77.0.2", 32).addDnsServer("10.77.0.2")
            .allowFamily(OsConstants.AF_INET6).addDisallowedApplication(vpnService.getPackageName());
    }
}
