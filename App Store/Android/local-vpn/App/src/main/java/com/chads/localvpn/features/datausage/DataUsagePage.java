package com.chads.localvpn.features.datausage;

import android.widget.TextView;
import com.chads.localvpn.data.SessionMetrics;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DataUsagePage extends FeaturePage {
    private TextView totals;
    public DataUsagePage(MainActivity host) { super(host); }
    @Override public String title() { return "Data Usage"; }

    @Override protected void build() {
        label("Full Traffic mode reports forwarded payload bytes, not total device or per-app usage. DNS counters are in memory.", 16);
        totals = label("", 18);
    }

    @Override public void refresh() {
        totals.setText("Status: " + VpnRuntimeStatus.snapshot().message
            + "\nSent bytes: " + SessionMetrics.sentBytes
            + "\nReceived bytes: " + SessionMetrics.receivedBytes
            + "\nAllowed events: " + SessionMetrics.allowed.get()
            + "\nBlocked events: " + SessionMetrics.blocked.get()
            + "\nError events: " + SessionMetrics.errors.get()
            + "\nDropped packets: " + SessionMetrics.dropped.get());
    }
}
