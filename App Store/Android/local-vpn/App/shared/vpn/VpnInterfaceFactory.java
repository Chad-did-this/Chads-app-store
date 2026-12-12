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
            .setMtu(NetworkLimits.VPN_INTERFACE_MAXIMUM_TRANSMISSION_UNIT_BYTES)
            .setBlocking(true)
            .addAddress(VpnVirtualNetworkAddresses.VPN_IPV4_ADDRESS, VpnVirtualNetworkAddresses.IPV4_HOST_PREFIX_BITS);

        if (vpnConfiguration.operatingMode == VpnOperatingMode.FIREWALL) {

            configureAppFirewallInterface(vpnService, vpnConfiguration, vpnInterfaceBuilder);

        } else {

            configureDnsFilterInterface(vpnService, vpnInterfaceBuilder);
        }

        if (VpnService.prepare(vpnService) != null) {
            throw new IOException("VPN permission unavailable");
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
                throw new IOException("The Local VPN app cannot block itself; remove it from the selection");
            }
            try {

                vpnInterfaceBuilder.addAllowedApplication(selectedApplicationPackage);

                numberOfIncludedApplications++;

            } catch (PackageManager.NameNotFoundException missingSelection) {
                throw new IOException("Selected app is unavailable: " + selectedApplicationPackage
                    + ". Update the App Firewall selection before starting.", missingSelection);
            }
        }
        if (numberOfIncludedApplications == 0) {
            throw new IOException("Select at least one installed app");
        }
        vpnInterfaceBuilder.addRoute(VpnVirtualNetworkAddresses.ALL_IPV4_DESTINATIONS, VpnVirtualNetworkAddresses.DEFAULT_ROUTE_PREFIX_BITS)
            .addAddress(VpnVirtualNetworkAddresses.VPN_IPV6_ADDRESS, VpnVirtualNetworkAddresses.IPV6_HOST_PREFIX_BITS)
            .addRoute(VpnVirtualNetworkAddresses.ALL_IPV6_DESTINATIONS, VpnVirtualNetworkAddresses.DEFAULT_ROUTE_PREFIX_BITS)
            .addDnsServer(VpnVirtualNetworkAddresses.VIRTUAL_DNS_IPV4_ADDRESS);
    }

    private static void configureDnsFilterInterface(VpnService vpnService,
            VpnService.Builder vpnInterfaceBuilder) throws PackageManager.NameNotFoundException {

        vpnInterfaceBuilder.addRoute(VpnVirtualNetworkAddresses.VIRTUAL_DNS_IPV4_ADDRESS, VpnVirtualNetworkAddresses.IPV4_HOST_PREFIX_BITS)
            .addDnsServer(VpnVirtualNetworkAddresses.VIRTUAL_DNS_IPV4_ADDRESS)
            .allowFamily(OsConstants.AF_INET6)
            .addDisallowedApplication(vpnService.getPackageName());
    }
}
