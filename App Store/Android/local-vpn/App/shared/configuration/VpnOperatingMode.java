package com.chads.localvpn.data;

public enum VpnOperatingMode {

    FULL("full", "Full traffic"),
    DNS("dns", "DNS filter"),
    FIREWALL("firewall", "App firewall");

    public final String savedModeValue;
    public final String displayLabel;

    VpnOperatingMode(String savedModeValue, String displayLabel) {

        this.savedModeValue = savedModeValue;
        this.displayLabel = displayLabel;
    }

    public static VpnOperatingMode parseSavedOperatingMode(String savedOperatingMode) {

        for (VpnOperatingMode availableMode : values()) {

            if (availableMode.savedModeValue.equals(savedOperatingMode)) {

                return availableMode;
            }
        }

        throw new IllegalArgumentException("Unknown VPN mode; select a valid mode on Home");
    }
}
