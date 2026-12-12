package com.chads.localvpn.features.datausage;

import android.widget.TextView;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnStatisticsSnapshot;
import com.chads.localvpn.data.NetworkOutcome;
import com.chads.localvpn.data.DnsPayloadDirection;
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

        addTextLabel("Session payload measurements in RAM. TCP/UDP totals exclude intercepted DNS. DNS totals include upstream "
            + "attempts and retries. These are not device, per-app or billing totals.", BODY_TEXT_SIZE_SP);
        displayedTrafficStatistics = addTextLabel("", STATUS_TEXT_SIZE_SP);
    }

    @Override
    public void refreshDisplayedPageData() {

        displayedTrafficStatistics.setText(formatTrafficStatistics());
    }

    private String formatTrafficStatistics() {

        VpnStatisticsSnapshot statistics = VpnSessionStatistics.getStatisticsSnapshot();

        return "Status: " + VpnRuntimeStatus.getCurrentRuntimeStatus().statusMessage
            + "\nTCP/UDP payload sent: " + statistics.forwardedSentBytes + " bytes"
            + "\nTCP/UDP payload received: " + statistics.forwardedReceivedBytes + " bytes"
            + "\nDNS upstream queries: " + statistics.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_QUERY) + " bytes"
            + "\nDNS upstream responses: " + statistics.getDnsPayloadBytes(DnsPayloadDirection.UPSTREAM_RESPONSE) + " bytes"
            + "\nLocal DNS replies generated: " + statistics.getDnsPayloadBytes(DnsPayloadDirection.LOCAL_REPLY_GENERATED) + " bytes"
            + "\nTCP connections established: " + statistics.getOutcomeCount(NetworkOutcome.TCP_CONNECTION_ESTABLISHED)
            + "\nUDP datagrams forwarded: " + statistics.getOutcomeCount(NetworkOutcome.UDP_DATAGRAM_FORWARDED)
            + "\nDNS queries resolved: " + statistics.getOutcomeCount(NetworkOutcome.DNS_QUERY_ALLOWED)
            + "\nDNS queries blocked: " + statistics.getOutcomeCount(NetworkOutcome.DNS_QUERY_BLOCKED)
            + "\nDNS queries failed: " + statistics.getOutcomeCount(NetworkOutcome.DNS_QUERY_FAILED)
            + "\nDestinations blocked: " + statistics.getOutcomeCount(NetworkOutcome.DESTINATION_BLOCKED)
            + "\nNetwork errors: " + statistics.networkErrors
            + "\nDropped packets: " + statistics.droppedPackets;
    }
}
