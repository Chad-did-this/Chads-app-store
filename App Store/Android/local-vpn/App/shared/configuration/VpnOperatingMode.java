package com.chads.localvpn.data;

public enum VpnOperatingMode {

    FULL("full", "Full traffic"),
    DNS("dns", "DNS filter"),
    FIREWALL("firewall", "App firewall");

    public final String value;
    public final String label;

    VpnOperatingMode(String savedModeValue, String displayLabel) {

        this.value = savedModeValue;
        this.label = displayLabel;
    }

    public static VpnOperatingMode parse(String savedOperatingMode) {

        for (VpnOperatingMode availableMode : values()) {

            if (availableMode.value.equals(savedOperatingMode)) {

                return availableMode;
            }
        }

        throw new IllegalArgumentException("Unknown VPN mode; select a valid mode on Home");
    }
}
