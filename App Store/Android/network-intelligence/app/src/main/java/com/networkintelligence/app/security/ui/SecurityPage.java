package com.networkintelligence.app.security.ui;

import java.util.List;
import com.networkintelligence.app.shared.ui.PageView;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.devices.model.Device;
import com.networkintelligence.app.security.analysis.WifiSecurityAnalysis;

public final class SecurityPage {
    public static void render(PageView view, WifiSnapshot snapshot, List<Device> devices, boolean scanned, Runnable scanButton) {
        String risk = WifiSecurityAnalysis.describe(snapshot.security);
        view.section("Wi-Fi security", snapshot.security + "\n" + risk);
        view.section("Internet exposure", "Not assessed from outside your network. Local port results cannot prove public exposure, router firewall rules, or UPnP status.");
        view.section("Local services", scanned ? "Open ports are observations, not proof of vulnerabilities. Review any unexpected service." : "Run a device scan to inspect common TCP services.");
        if (scanned) for (Device d : devices) if (!d.open.isEmpty()) view.section(d.ip, "Confirmed reachable TCP: " + d.open);
        view.section("Privacy and trust", "No listener, root, packet interception, credential collection or automatic internet scans. Scan results are kept in memory. Devices are unverified; an IP address is not proof of identity.");
        scanButton.run();
    }
}
