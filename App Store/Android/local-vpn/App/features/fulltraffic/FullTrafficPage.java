package com.chads.localvpn.features.fulltraffic;

import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class FullTrafficPage extends FeaturePage {

    public FullTrafficPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Full Traffic / Local Proxy";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Experimental full mode uses one local authenticated SOCKS5 proxy for TCP/UDP forwarding. It does not connect "
            + "to an external VPN provider.", BODY_TEXT_SIZE_SP);
        addTextLabel("Domain, IP and port rules operate together in this mode. App Firewall remains separate. Encrypted DNS and "
            + "HTTPS are not decrypted. UDP and device interoperability require testing.", BODY_TEXT_SIZE_SP);
        addTextLabel("The proxy is internal to the VPN; there is no user-configurable external proxy in this version. Select Full "
            + "Traffic on Home and start the VPN there.", BODY_TEXT_SIZE_SP);
    }
}
