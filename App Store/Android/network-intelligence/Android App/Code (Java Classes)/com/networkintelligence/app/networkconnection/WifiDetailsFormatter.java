package com.networkintelligence.app.networkconnection;

public final class WifiDetailsFormatter {
    private WifiDetailsFormatter() {
    }


    public static String visibleSsid(String ssid) {
        if (ssid == null || ssid.isEmpty() || "<unknown ssid>".equalsIgnoreCase(ssid)) {
            return "Unavailable (Android permission or location settings)";
        }

        if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            return ssid.substring(1, ssid.length() - 1);
        }

        return ssid;
    }


    public static String visibleBssid(String bssid) {
        if (bssid == null || bssid.isEmpty() || "02:00:00:00:00:00".equals(bssid)) {
            return "Unavailable (Android permission or location settings)";
        }

        return bssid;
    }


    public static int channelForFrequency(int frequencyMhz) {
        if (frequencyMhz == 2484) {
            return 14;
        }

        if (frequencyMhz == 5935) {
            return 2;
        }

        if (frequencyMhz >= 2412 && frequencyMhz <= 2472 && (frequencyMhz - 2412) % 5 == 0) {
            return (frequencyMhz - 2407) / 5;
        }

        if (frequencyMhz >= 5955 && frequencyMhz <= 7115 && (frequencyMhz - 5955) % 5 == 0) {
            return (frequencyMhz - 5950) / 5;
        }

        if (frequencyMhz >= 4910 && frequencyMhz <= 4980 && frequencyMhz % 5 == 0) {
            return (frequencyMhz - 4000) / 5;
        }

        if (frequencyMhz >= 5005 && frequencyMhz <= 5895 && frequencyMhz % 5 == 0) {
            return (frequencyMhz - 5000) / 5;
        }

        return -1;
    }


    public static String wifiStandard(int standardCode) {
        switch (standardCode) {
            case 1:
                return "Legacy (802.11a/b/g)";
            case 4:
                return "Wi-Fi 4 (802.11n)";
            case 5:
                return "Wi-Fi 5 (802.11ac)";
            case 6:
                return "Wi-Fi 6 / 6E (802.11ax)";
            case 7:
                return "WiGig (802.11ad)";
            case 8:
                return "Wi-Fi 7 (802.11be)";
            default:
                return "Unavailable";
        }
    }


    public static String securityAssessment(String reportedSecurity) {
        String security = reportedSecurity.toUpperCase(java.util.Locale.ROOT);

        if (security.contains("WEP") || security.equals("OPEN") || security.equals("[ESS]")) {
            return "Weak or unencrypted Wi-Fi indicated. Review router encryption.";
        }

        if (security.contains("OWE")) {
            return "Enhanced Open encrypts the wireless link without authenticating the network.";
        }

        if (security.contains("WPA") || security.contains("EAP")
            || security.contains("SAE") || security.contains("WAPI")
            || security.contains("PSK") || security.contains("DPP")) {
            return "Wi-Fi authentication/encryption reported. Overall network security is unverified.";
        }

        return "Encryption status cannot be fully assessed.";
    }
}
