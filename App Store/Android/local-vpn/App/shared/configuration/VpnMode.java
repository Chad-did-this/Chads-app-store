package com.chads.localvpn.data;

public enum VpnMode {
    FULL("full", "Full traffic"), DNS("dns", "DNS filter"), FIREWALL("firewall", "App firewall");
    public final String value;
    public final String label;

    VpnMode(String value, String label) { this.value = value; this.label = label; }

    public static VpnMode parse(String value) {
        for (VpnMode mode : values()) if (mode.value.equals(value)) return mode;
        throw new IllegalArgumentException("Unknown VPN mode; select a valid mode on Home");
    }
}
