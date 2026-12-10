package com.chads.localvpn.features.dnsmanager;

import android.widget.EditText;
import com.chads.localvpn.dns.DnsResolverAddressParser;
import java.io.IOException;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DnsManagerPage extends FeaturePage {
    public DnsManagerPage(MainActivity host) { super(host); }
    @Override
    public String getPageTitle() {

        return "DNS Manager";
    }

    @Override
    protected void buildPageContent() {
        addTextLabel("Applies in Full Traffic and DNS Filter modes. DNS traffic is unencrypted and uses only the resolver below.", 16);
        addTextLabel("IPv4 DNS resolver", 14);
        EditText dnsResolverAddressInput = addEditableTextField(settings.getSavedDnsResolverAddress(), true);
        addActionButton("Save resolver", () -> {
            String enteredDnsResolverAddress = dnsResolverAddressInput.getText().toString().trim();
            try { DnsResolverAddressParser.parseNumericDnsResolverAddress(enteredDnsResolverAddress); }
            catch (IOException invalid) { showUserMessage("Enter a valid IPv4 address"); return; }
            settings.saveVpnSettings(settings.getSavedOperatingMode(), settings.getSavedDomainBlockingRules(), enteredDnsResolverAddress, settings.getSavedBlockedApplicationPackages());
            showSettingsSavedMessage();
        });
    }
}
