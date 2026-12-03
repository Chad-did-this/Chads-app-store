package com.networkintelligence.app.networkconfiguration.connection;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.LinkProperties;
import android.net.LinkAddress;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import java.net.Inet4Address;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;
import com.networkintelligence.app.router.gateway.GatewayDetails;
import com.networkintelligence.app.wifi.connection.WifiDetails;

public final class WifiSnapshot {
    public final Network network;
    public final ConnectivityManager manager;
    public final WifiManager wifi;
    public final LinkProperties links;
    public final WifiInfo info;
    public final NetworkCapabilities capabilities;
    public final long own;
    public final int prefix;
    public final String gateway;
    public final String security;

    public WifiSnapshot(Context context) {
        manager = context.getSystemService(ConnectivityManager.class);
        wifi = context.getApplicationContext().getSystemService(WifiManager.class);
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) throw new IllegalStateException("Connect directly to Wi-Fi first. VPN or mobile-only connections are not scanned.");
        network = active;
        capabilities = caps;
        links = manager.getLinkProperties(network);
        if (links == null) throw new IllegalStateException("Wi-Fi configuration unavailable.");
        info = wifi.getConnectionInfo();
        long address = -1;
        int length = 0;
        for (LinkAddress a : links.getLinkAddresses()) {
            if (a.getAddress() instanceof Inet4Address) { address = NetworkScope.number(a.getAddress().getAddress()); length = a.getPrefixLength(); break; }
        }
        own = address;
        prefix = length;
        gateway = GatewayDetails.address(links);
        security = WifiDetails.security(info, wifi);
    }


    public boolean current() {
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = manager.getNetworkCapabilities(network);
        if (!network.equals(active) || caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false;
        LinkProperties now = manager.getLinkProperties(network);
        return now != null && links.getLinkAddresses().equals(now.getLinkAddresses()) && links.getRoutes().equals(now.getRoutes());
    }


    public String details() {
        StringBuilder out = new StringBuilder();
        out.append(WifiDetails.describe(info));
        out.append("Security: ").append(security).append("\n\nIPv4: ").append(own < 0 ? "Unavailable" : NetworkScope.format(own) + "/" + prefix).append("\nGateway: ").append(gateway).append("\nInterface: ").append(links.getInterfaceName()).append("\nMTU: ").append(links.getMtu()).append("\nDNS: ").append(links.getDnsServers()).append("\nAddresses: ").append(links.getLinkAddresses()).append("\nRoutes: ").append(links.getRoutes()).append("\nPrivate DNS: ").append(Build.VERSION.SDK_INT >= 28 && links.isPrivateDnsActive() ? "Active" : "Not reported active").append("\nInternet validated by Android: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? "Yes" : "No").append("\nCaptive portal detected: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ? "Yes" : "No");
        return out.toString();
    }
}
