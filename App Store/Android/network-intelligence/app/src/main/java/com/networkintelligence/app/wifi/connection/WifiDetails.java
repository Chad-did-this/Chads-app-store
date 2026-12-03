package com.networkintelligence.app.wifi.connection;

import android.net.wifi.*;
import android.os.Build;

public final class WifiDetails {
    private WifiDetails() {}

    public static String security(WifiInfo info, WifiManager wifi) {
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
        return s;
    }

    public static String describe(WifiInfo info) {
        StringBuilder out = new StringBuilder();
        if (info != null) {
            out.append("SSID: ").append(info.getSSID()).append("\nBSSID: ").append(info.getBSSID()).append("\nSignal: ").append(info.getRssi()).append(" dBm\nFrequency: ").append(info.getFrequency()).append(" MHz\nLink speed: ").append(info.getLinkSpeed()).append(" Mbps (not internet speed)\n");
            int f = info.getFrequency();
            int channel = f == 2484 ? 14 : f >= 2412 && f <= 2472 ? (f - 2407) / 5 : f >= 5955 && f <= 7115 ? (f - 5950) / 5 : f >= 5000 && f <= 5900 ? (f - 5000) / 5 : -1;
            out.append("Channel: ").append(channel < 0 ? "Unavailable" : channel).append('\n');
            if (Build.VERSION.SDK_INT >= 30) out.append("Wi-Fi standard code: ").append(info.getWifiStandard()).append('\n');
        }
        return out.toString();
    }
}
