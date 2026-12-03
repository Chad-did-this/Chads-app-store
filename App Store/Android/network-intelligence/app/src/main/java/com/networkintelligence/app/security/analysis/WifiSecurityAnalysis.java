package com.networkintelligence.app.security.analysis;

import java.util.Locale;

public final class WifiSecurityAnalysis {
    private WifiSecurityAnalysis() {}

    public static String describe(String reported) {
        String security = reported.toUpperCase(Locale.ROOT);
        if (security.contains("WEP") || security.equals("OPEN") || security.equals("[ESS]")) {
            return "Weak or unencrypted Wi-Fi indicated. Review router encryption.";
        }
        if (security.contains("WPA") || security.contains("EAP") || security.contains("SAE")) {
            return "Wi-Fi authentication/encryption reported; this does not establish overall security.";
        }
        return "Encryption status cannot be fully assessed.";
    }
}
