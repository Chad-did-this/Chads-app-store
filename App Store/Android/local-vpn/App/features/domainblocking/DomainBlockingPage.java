package com.chads.localvpn.features.domainblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DomainBlockingPage extends FeaturePage {
    public DomainBlockingPage(MainActivity host) { super(host); }
    @Override
    public String getPageTitle() {

        return "Domain Blocking";
    }

    @Override
    protected void buildPageContent() {
        addTextLabel("Applies in Full Traffic and DNS Filter modes. Ordinary DNS only; encrypted DNS may bypass these rules.", 16);
        addTextLabel("Blocked domains (one per line; includes subdomains)", 14);
        EditText domainBlockingRulesInput = addEditableTextField(settings.getSavedDomainBlockingRules(), false);
        domainBlockingRulesInput.setHint("example.com");
        addActionButton("Add sample ad / tracker rules", () -> {
            String enteredDomainBlockingRules = domainBlockingRulesInput.getText().toString();
            domainBlockingRulesInput.setText(enteredDomainBlockingRules + (enteredDomainBlockingRules.isBlank() ? "" : "\n")
                + "doubleclick.net\ngooglesyndication.com\ngoogleadservices.com\napp-measurement.com");
        });
        addActionButton("Save domain rules", () -> {
            settings.saveVpnSettings(settings.getSavedOperatingMode(), domainBlockingRulesInput.getText().toString(), settings.getSavedDnsResolverAddress(), settings.getSavedBlockedApplicationPackages());
            showSettingsSavedMessage();
        });
    }
}
