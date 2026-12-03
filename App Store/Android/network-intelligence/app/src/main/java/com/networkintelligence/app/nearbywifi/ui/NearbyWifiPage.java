package com.networkintelligence.app.nearbywifi.ui;

import android.net.wifi.ScanResult;
import java.util.List;
import com.networkintelligence.app.shared.ui.PageView;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.nearbywifi.discovery.NearbyWifiDiscovery;

public final class NearbyWifiPage {
    public static void render(PageView view, WifiSnapshot snapshot) {
        view.section("Visible Wi-Fi networks", "Android-provided cached access point observations. May be stale; location permission and location services may be required.");
        view.add(view.button("Request updated Wi-Fi scan", () -> { try { boolean accepted = NearbyWifiDiscovery.request(snapshot.wifi); view.status(accepted ? "Wi-Fi refresh requested; reopen tab for results" : "Scan throttled or unavailable"); } catch (Exception e) { view.status("Wi-Fi scan permission unavailable"); } }));
        try {
            List<ScanResult> results = NearbyWifiDiscovery.results(snapshot.wifi);
            for (ScanResult r : results) view.section(r.SSID == null || r.SSID.isEmpty() ? "Hidden network" : r.SSID, "BSSID: " + r.BSSID + "\nSignal: " + r.level + " dBm\nFrequency: " + r.frequency + " MHz\n" + r.capabilities + "\nObservation age: " + NearbyWifiDiscovery.ageSeconds(r) + " seconds");
            if (results.isEmpty()) view.section("No results", "Enable precise location for this app and Android location services, then request a scan.");
        } catch (Exception e) { view.section("Unavailable", "Android did not grant access to Wi-Fi scan results."); }
    }
}
