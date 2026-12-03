package com.networkintelligence.app.screens.pages.devices;

import com.networkintelligence.app.devicediscovery.DiscoveredDevice;
import com.networkintelligence.app.devicediscovery.Ipv4ScanScope;
import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class DevicesPage {
    private DevicesPage() {
    }


    public static void render(AppViews views, DiagnosticsState state, PageActions actions) {
        views.addSection(
            "Device discovery",
            "Only responding endpoints are shown. An unanswered probe does not mean a device is offline. "
                + "Scans cover the local /24 portion or smaller subnet. No MAC address or name is guessed."
        );
        views.addSection("This phone", state.connection.ipv4Address() < 0
            ? "IPv4 unavailable"
            : Ipv4ScanScope.format(state.connection.ipv4Address()));
        views.addSection(
            "Configured gateway",
            state.connection.gatewayAddress() + "\nConfiguration, not a reachability result."
        );

        if (!state.scanCompleted) {
            views.addSection("Results", state.scanning ? "Scan in progress" : "No completed scan yet.");
        } else if (state.devices.isEmpty()) {
            views.addSection("Results", "No other endpoint responded to the tested TCP ports.");
        } else {
            for (DiscoveredDevice device : state.devices) {
                views.addSection(device.ipAddress, device.describe());
            }
        }

        views.addScanControl(state, actions);
    }
}
