package com.networkintelligence.app.screens.pages.map;

import android.content.Context;

import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.networkmap.NetworkMapView;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class MapPage {
    private MapPage() {
    }


    public static void render(AppViews views, Context context, DiagnosticsState state, PageActions actions) {
        views.addSection(
            "Logical network map",
            "The gateway and phone come from Android configuration. Other nodes are responding endpoints. "
                + "Lines show shared local network membership, not physical links or device locations."
        );

        if (state.connection.ipv4Address() >= 0) {
            NetworkMapView map = new NetworkMapView(
                context, state.connection.ipv4Address(), state.connection.gatewayAddress(), state.devices
            );
            views.addView(map, map.requiredHeight());
        } else {
            views.addSection("Map unavailable", "The connected Wi-Fi network has no IPv4 address.");
        }

        views.addScanControl(state, actions);
    }
}
