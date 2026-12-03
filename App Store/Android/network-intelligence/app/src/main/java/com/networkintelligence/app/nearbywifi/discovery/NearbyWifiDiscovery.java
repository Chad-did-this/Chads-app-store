package com.networkintelligence.app.nearbywifi.discovery;

import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

public final class NearbyWifiDiscovery {
    private NearbyWifiDiscovery() {}

    public static boolean request(WifiManager wifi) { return wifi.startScan(); }

    public static List<ScanResult> results(WifiManager wifi) {
        List<ScanResult> results = new ArrayList<>(wifi.getScanResults());
        results.sort((a,b) -> Integer.compare(b.level,a.level));
        return results;
    }

    public static long ageSeconds(ScanResult result) {
        return Math.max(0, (SystemClock.elapsedRealtime()*1000L-result.timestamp)/1000000L);
    }
}
