package com.networkintelligence.app;

import android.content.Context;
import android.net.*;
import android.net.wifi.*;
import android.os.Build;
import java.net.*;
import java.util.*;

final class WifiSnapshot {
    final Network network;
    final ConnectivityManager manager;
    final WifiManager wifi;
    final LinkProperties links;
    final WifiInfo info;
    final NetworkCapabilities capabilities;
    final long own;
    final int prefix;
    final String gateway;
    final String security;

    WifiSnapshot(Context context) {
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
        String g = "Unavailable";
        for (RouteInfo route : links.getRoutes()) {
            if (route.isDefaultRoute() && route.getGateway() instanceof Inet4Address) { g = route.getGateway().getHostAddress(); break; }
        }
        gateway = g;
        String s = "Unavailable (location permission or scan data needed)";
        try {
            if (Build.VERSION.SDK_INT >= 31 && info != null) {
                switch (info.getCurrentSecurityType()) {
                    case 0: s = "Open"; break;
                    case 1: s = "WEP"; break;
                    case 2: s = "WPA/WPA2 personal (PSK)"; break;
                    case 3: s = "Enterprise (EAP)"; break;
                    case 4: s = "WPA3 personal (SAE)"; break;
                    case 5: s = "WPA3 enterprise 192-bit"; break;
                    case 6: s = "Enhanced Open (OWE)"; break;
                    default: break;
                }
            }
            if (s.startsWith("Unavailable") && info != null) {
                for (ScanResult ap : wifi.getScanResults()) {
                    if (ap.BSSID != null && ap.BSSID.equals(info.getBSSID())) { s = ap.capabilities; break; }
                }
            }
        } catch (SecurityException ignored) { }
        security = s;
    }


    boolean current() {
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = manager.getNetworkCapabilities(network);
        if (!network.equals(active) || caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false;
        LinkProperties now = manager.getLinkProperties(network);
        return now != null && links.getLinkAddresses().equals(now.getLinkAddresses()) && links.getRoutes().equals(now.getRoutes());
    }


    String details() {
        StringBuilder out = new StringBuilder();
        if (info != null) {
            out.append("SSID: ").append(info.getSSID()).append("\nBSSID: ").append(info.getBSSID()).append("\nSignal: ").append(info.getRssi()).append(" dBm\nFrequency: ").append(info.getFrequency()).append(" MHz\nLink speed: ").append(info.getLinkSpeed()).append(" Mbps (not internet speed)\n");
            int f = info.getFrequency();
            int channel = f == 2484 ? 14 : f >= 2412 && f <= 2472 ? (f - 2407) / 5 : f >= 5955 && f <= 7115 ? (f - 5950) / 5 : f >= 5000 && f <= 5900 ? (f - 5000) / 5 : -1;
            out.append("Channel: ").append(channel < 0 ? "Unavailable" : channel).append('\n');
            if (Build.VERSION.SDK_INT >= 30) out.append("Wi-Fi standard code: ").append(info.getWifiStandard()).append('\n');
        }
        out.append("Security: ").append(security).append("\n\nIPv4: ").append(own < 0 ? "Unavailable" : NetworkScope.format(own) + "/" + prefix).append("\nGateway: ").append(gateway).append("\nInterface: ").append(links.getInterfaceName()).append("\nMTU: ").append(links.getMtu()).append("\nDNS: ").append(links.getDnsServers()).append("\nAddresses: ").append(links.getLinkAddresses()).append("\nRoutes: ").append(links.getRoutes()).append("\nPrivate DNS: ").append(Build.VERSION.SDK_INT >= 28 && links.isPrivateDnsActive() ? "Active" : "Not reported active").append("\nInternet validated by Android: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? "Yes" : "No").append("\nCaptive portal detected: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) ? "Yes" : "No");
        return out.toString();
    }
}
