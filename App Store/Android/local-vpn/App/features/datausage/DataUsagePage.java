package com.chads.localvpn.features.datausage;

import android.widget.TextView;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DataUsagePage extends FeaturePage {

    private TextView displayedTrafficStatistics;
    public DataUsagePage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Data Usage";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Full Traffic mode reports forwarded payload bytes, not total device or per-app usage. DNS counters are in "
            + "memory.", BODY_TEXT_SIZE_SP);
        displayedTrafficStatistics = addTextLabel("", STATUS_TEXT_SIZE_SP);
    }

    @Override
    public void refreshDisplayedPageData() {

        displayedTrafficStatistics.setText(formatTrafficStatistics());
    }

    private String formatTrafficStatistics() {

        return "Status: " + VpnRuntimeStatus.getCurrentRuntimeStatus().statusMessage
            + "\nSent bytes: " + VpnSessionStatistics.totalForwardedSentBytes
            + "\nReceived bytes: " + VpnSessionStatistics.totalForwardedReceivedBytes
            + "\nAllowed events: " + VpnSessionStatistics.allowedEventCount.get()
            + "\nBlocked events: " + VpnSessionStatistics.blockedEventCount.get()
            + "\nError events: " + VpnSessionStatistics.errorEventCount.get()
            + "\nDropped packets: " + VpnSessionStatistics.droppedPacketCount.get();
    }
}
