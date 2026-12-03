package com.networkintelligence.app.screens.pages.security;

import com.networkintelligence.app.networkconnection.WifiDetailsFormatter;
import com.networkintelligence.app.devicediscovery.DiscoveredDevice;
import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class SecurityPage {
    private SecurityPage() {
    }


    public static void render(AppViews views, DiagnosticsState state, PageActions actions) {
        String security = state.connection.security();
        views.addSection("Wi-Fi security", security + "\n" + WifiDetailsFormatter.securityAssessment(security));
        views.addSection(
            "Internet exposure",
            "Not assessed from outside your network. Local port results cannot establish public exposure, "
                + "router firewall rules, or UPnP status."
        );
        views.addSection("Local services", state.scanCompleted
            ? "Open ports are observations, not proof of vulnerabilities. Review any unexpected service."
            : "Run a device scan to inspect common TCP services.");

        for (DiscoveredDevice device : state.devices) {
            if (!device.openPorts.isEmpty()) {
                views.addSection(device.ipAddress, "Confirmed reachable TCP ports: " + device.openPorts);
            }
        }

        views.addSection(
            "Privacy and trust",
            "No listener, root, packet interception, credential collection or automatic internet scans. "
                + "Results stay in memory. An IP address is not proof of device identity."
        );
        views.addScanControl(state, actions);
    }
}
