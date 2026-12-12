package com.chads.localvpn.features.domainblocking;

import android.widget.EditText;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DomainBlockingPage extends FeaturePage {

    private static final String SAMPLE_TRACKER_DOMAIN_RULES =
        "doubleclick.net\ngooglesyndication.com\ngoogleadservices.com\napp-measurement.com";

    public DomainBlockingPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Domain Blocking";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Applies in Full Traffic and DNS Filter modes. Ordinary DNS only; encrypted DNS may bypass these rules.", BODY_TEXT_SIZE_SP);

        addTextLabel("Blocked domains (one per line; includes subdomains)", HELP_TEXT_SIZE_SP);

        EditText domainBlockingRulesInput = addEditableTextField(savedVpnSettings.getSavedDomainBlockingRules(), false);

        domainBlockingRulesInput.setHint("example.com");

        addActionButton("Add sample ad / tracker rules", () -> appendSampleTrackerDomainRules(domainBlockingRulesInput));

        addActionButton("Save domain rules", () -> saveEnteredDomainBlockingRules(domainBlockingRulesInput));
    }

    private void appendSampleTrackerDomainRules(EditText domainBlockingRulesInput) {

        String enteredDomainBlockingRules = domainBlockingRulesInput.getText().toString();

        String separatorBeforeSampleRules = enteredDomainBlockingRules.isBlank() ? "" : "\n";

        domainBlockingRulesInput.setText(
            enteredDomainBlockingRules + separatorBeforeSampleRules + SAMPLE_TRACKER_DOMAIN_RULES);
    }

    private void saveEnteredDomainBlockingRules(EditText domainBlockingRulesInput) {

        String canonicalDomainRules;

        try {
            canonicalDomainRules = new DomainBlockingRules(domainBlockingRulesInput.getText().toString()).getCanonicalRulesText();
        } catch (IllegalArgumentException invalidRule) {
            showUserMessage(invalidRule.getMessage());
            return;
        }

        savedVpnSettings.saveVpnSettings(
            savedVpnSettings.getSavedOperatingMode(),
            canonicalDomainRules,
            savedVpnSettings.getSavedDnsResolverAddress(),
            savedVpnSettings.getSavedBlockedApplicationPackages());

        domainBlockingRulesInput.setText(canonicalDomainRules);
        showSettingsSavedMessage();
    }
}
