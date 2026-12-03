package com.networkintelligence.app.devices.ui;

import java.util.List;
import com.networkintelligence.app.shared.ui.PageView;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;
import com.networkintelligence.app.devices.model.Device;

public final class DevicesPage {
    public static void render(PageView view, WifiSnapshot snapshot, List<Device> devices, boolean scanned, boolean scanning, Runnable scanButton) {
        view.section("Device discovery", "Only responding endpoints are shown. An unanswered probe does not mean a device is offline. Scan limited to the local /24 portion or smaller subnet. No MAC address or name is guessed.");
        view.section("This phone", snapshot.own < 0 ? "IPv4 unavailable" : NetworkScope.format(snapshot.own));
        view.section("Configured gateway", snapshot.gateway + "\nConfiguration, not a reachability result.");
        if (!scanned) view.section("Results", scanning ? "Scan in progress" : "No completed scan yet.");
        else if (devices.isEmpty()) view.section("Results", "No other endpoint responded to the tested TCP ports.");
        else for (Device d : devices) view.section(d.ip, d.description());
        scanButton.run();
    }
}
