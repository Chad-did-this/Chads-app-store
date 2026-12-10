package com.chads.localvpn.features.dnsmanager;

import android.widget.EditText;
import com.chads.localvpn.dns.DnsResolverAddressParser;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;
import java.io.IOException;

public final class DnsManagerPage extends FeaturePage {

    public DnsManagerPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "DNS Manager";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Applies in Full Traffic and DNS Filter modes. DNS traffic is unencrypted and uses only the resolver below.", BODY_TEXT_SIZE_SP);

        addTextLabel("IPv4 DNS resolver", HELP_TEXT_SIZE_SP);

        EditText dnsResolverAddressInput = addEditableTextField(savedVpnSettings.getSavedDnsResolverAddress(), true);

        addActionButton("Save resolver", () -> saveEnteredDnsResolverAddress(dnsResolverAddressInput));
    }

    private void saveEnteredDnsResolverAddress(EditText dnsResolverAddressInput) {

        String enteredDnsResolverAddress = dnsResolverAddressInput.getText().toString().trim();

        if (!isValidDnsResolverAddress(enteredDnsResolverAddress)) {
            showUserMessage("Enter a valid IPv4 address");
            return;
        }

        savedVpnSettings.saveVpnSettings(
            savedVpnSettings.getSavedOperatingMode(),
            savedVpnSettings.getSavedDomainBlockingRules(),
            enteredDnsResolverAddress,
            savedVpnSettings.getSavedBlockedApplicationPackages());

        showSettingsSavedMessage();
    }

    private boolean isValidDnsResolverAddress(String enteredDnsResolverAddress) {

        try {
            DnsResolverAddressParser.parseNumericDnsResolverAddress(enteredDnsResolverAddress);
            return true;
        } catch (IOException invalidResolverAddress) {
            return false;
        }
    }
}
