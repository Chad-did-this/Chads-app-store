package com.networkintelligence.app.screens.state;

import com.networkintelligence.app.networkconnection.WifiConnectionSnapshot;
import com.networkintelligence.app.devicediscovery.DiscoveredDevice;

import java.util.ArrayList;
import java.util.List;

public final class DiagnosticsState {
    public WifiConnectionSnapshot connection;
    public List<DiscoveredDevice> devices = new ArrayList<>();
    public boolean scanCompleted;
    public boolean scanning;
    public boolean testingInternet;
    public String internetResult = "Not tested. External diagnostics are optional.";


    public boolean isBusy() {
        return scanning || testingInternet;
    }


    public void resetResults() {
        devices = new ArrayList<>();
        scanCompleted = false;
        scanning = false;
        testingInternet = false;
        internetResult = "Not tested. External diagnostics are optional.";
    }
}
