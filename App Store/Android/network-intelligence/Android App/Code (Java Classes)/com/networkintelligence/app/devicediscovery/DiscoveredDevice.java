package com.networkintelligence.app.devicediscovery;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DiscoveredDevice {
    public final long numericAddress;
    public final String ipAddress;
    public final List<Integer> openPorts;
    public final String role;


    public DiscoveredDevice(long numericAddress, List<Integer> openPorts, String role) {
        this.numericAddress = numericAddress;
        this.ipAddress = Ipv4ScanScope.format(numericAddress);
        this.openPorts = Collections.unmodifiableList(new ArrayList<>(openPorts));
        this.role = role;
    }


    public String describe() {
        String services = openPorts.isEmpty()
            ? "No tested TCP ports confirmed open"
            : "Open TCP ports: " + openPorts;

        return role + "\n" + ipAddress + "\n" + services;
    }
}
