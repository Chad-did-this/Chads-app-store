package com.networkintelligence.app.router.gateway;

import android.net.LinkProperties;
import android.net.RouteInfo;
import java.net.Inet4Address;

public final class GatewayDetails {
    private GatewayDetails() {}

    public static String address(LinkProperties links) {
        String g = "Unavailable";
        for (RouteInfo route : links.getRoutes()) {
            if (route.isDefaultRoute() && route.getGateway() instanceof Inet4Address) { g = route.getGateway().getHostAddress(); break; }
        }
        return g;
    }
}
