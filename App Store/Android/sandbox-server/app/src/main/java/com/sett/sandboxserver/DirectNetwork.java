package com.sett.sandboxserver;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

final class DirectNetwork {
    private DirectNetwork() {}

    // Examine the active upstream, never the hotspot's client-facing interface.
    static List<String> candidates(Context context) {
        List<String> v4 = new ArrayList<>(), v6 = new ArrayList<>();
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager == null) return v4;
        Network active = manager.getActiveNetwork();
        if (active == null) return v4;
        NetworkCapabilities caps = manager.getNetworkCapabilities(active);
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return v4;
        LinkProperties properties = manager.getLinkProperties(active);
        if (properties == null) return v4;
        for (LinkAddress link : properties.getLinkAddresses()) {
            InetAddress a = link.getAddress();
            if (!DirectAddress.eligible(a)) continue;
            (a instanceof Inet4Address ? v4 : v6).add(DirectAddress.host(a));
        }
        v4.addAll(v6);
        return v4;
    }
}
