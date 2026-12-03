package com.networkintelligence.app.screens.pages.nearbywifi;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.SystemClock;

import com.networkintelligence.app.networkconnection.WifiDetailsFormatter;
import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.PageActions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class NearbyWifiPage {
    private NearbyWifiPage() {
    }


    public static void render(AppViews views, Context context, PageActions actions) {
        views.addSection(
            "Visible Wi-Fi networks",
            "Android-provided access point observations. Results can be cached. "
                + "Precise location permission and Android location services may be required."
        );

        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            views.addSection("Permission needed", "Allow precise location to read nearby Wi-Fi results.");
            views.addButton("Allow Wi-Fi location details", true, actions::requestLocationPermission);
            return;
        }

        views.addButton("Request updated Wi-Fi scan", true, actions::requestNearbyScan);
        WifiManager wifiManager = context.getApplicationContext().getSystemService(WifiManager.class);

        if (wifiManager == null) {
            views.addSection("Unavailable", "Android Wi-Fi service is unavailable.");
            return;
        }

        try {
            List<ScanResult> results = new ArrayList<>(wifiManager.getScanResults());
            results.sort(Comparator.comparingInt((ScanResult result) -> result.level).reversed());

            for (ScanResult result : results) {
                long ageSeconds = Math.max(
                    0, (SystemClock.elapsedRealtime() * 1000L - result.timestamp) / 1_000_000L
                );
                int channel = WifiDetailsFormatter.channelForFrequency(result.frequency);
                String title = result.SSID == null || result.SSID.isEmpty()
                    ? "Hidden network"
                    : result.SSID;

                views.addSection(
                    title,
                    "BSSID: " + WifiDetailsFormatter.visibleBssid(result.BSSID)
                        + "\nSignal: " + result.level + " dBm"
                        + "\nFrequency: " + result.frequency + " MHz"
                        + "\nChannel: " + (channel < 0 ? "Unavailable" : Integer.toString(channel))
                        + "\n" + result.capabilities
                        + "\nObservation age: " + ageSeconds + " seconds"
                );
            }

            if (results.isEmpty()) {
                views.addSection(
                    "No results",
                    "Enable precise location for this app and Android location services, then request a scan."
                );
            }
        } catch (SecurityException unavailable) {
            views.addSection("Unavailable", "Android did not grant access to Wi-Fi scan results.");
        }
    }
}
