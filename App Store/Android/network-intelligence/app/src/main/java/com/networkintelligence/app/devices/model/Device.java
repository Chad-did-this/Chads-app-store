package com.networkintelligence.app.devices.model;

import java.util.ArrayList;
import java.util.List;

public final class Device {
    public final String ip;
    public final List<Integer> open = new ArrayList<>();
    public boolean responded;
    public String role = "Discovered endpoint";
    public Device(String ip) { this.ip = ip; }
    public String description() { return role + "\n" + ip + "\n" + (open.isEmpty() ? "No tested TCP ports confirmed open" : "Open TCP ports: " + open); }
}
