package com.chads.localvpn.features.datausage;

import android.widget.TextView;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DataUsagePage extends FeaturePage {
    private TextView displayedTrafficStatistics;
    public DataUsagePage(MainActivity host) {

        super(host);
    }

    @Override
    public String title() {

        return "Data Usage";
    }

    @Override
    protected void build() {
        label("Full Traffic mode reports forwarded payload bytes, not total device or per-app usage. DNS counters are in memory.", 16);
        displayedTrafficStatistics = label("", 18);
    }

    @Override
    public void refresh() {
        displayedTrafficStatistics.setText(formatTrafficStatistics());
    }

    private String formatTrafficStatistics() {

        return "Status: " + VpnRuntimeStatus.snapshot().message
            + "\nSent bytes: " + VpnSessionStatistics.sentBytes
            + "\nReceived bytes: " + VpnSessionStatistics.receivedBytes
            + "\nAllowed events: " + VpnSessionStatistics.allowedEventCount.get()
            + "\nBlocked events: " + VpnSessionStatistics.blockedEventCount.get()
            + "\nError events: " + VpnSessionStatistics.errorEventCount.get()
            + "\nDropped packets: " + VpnSessionStatistics.droppedPacketCount.get();
    }
}
