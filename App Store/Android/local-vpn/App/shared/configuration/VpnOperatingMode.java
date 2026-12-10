package com.chads.localvpn.data;

public enum VpnOperatingMode {
    FULL("full", "Full traffic"), DNS("dns", "DNS filter"), FIREWALL("firewall", "App firewall");
    public final String value;
    public final String label;

    VpnOperatingMode(String value, String label) { this.value = value; this.label = label; }

    public static VpnOperatingMode parse(String value) {
        for (VpnOperatingMode mode : values()) if (mode.value.equals(value)) return mode;
        throw new IllegalArgumentException("Unknown VPN mode; select a valid mode on Home");
    }
}
