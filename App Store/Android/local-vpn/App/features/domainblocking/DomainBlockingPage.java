package com.chads.localvpn.features.domainblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DomainBlockingPage extends FeaturePage {
    public DomainBlockingPage(MainActivity host) { super(host); }
    @Override
    public String title() {

        return "Domain Blocking";
    }

    @Override
    protected void build() {
        label("Applies in Full Traffic and DNS Filter modes. Ordinary DNS only; encrypted DNS may bypass these rules.", 16);
        label("Blocked domains (one per line; includes subdomains)", 14);
        EditText domains = field(settings.getSavedDomainBlockingRules(), false);
        domains.setHint("example.com");
        button("Add sample ad / tracker rules", () -> {
            String old = domains.getText().toString();
            domains.setText(old + (old.isBlank() ? "" : "\n")
                + "doubleclick.net\ngooglesyndication.com\ngoogleadservices.com\napp-measurement.com");
        });
        button("Save domain rules", () -> {
            settings.saveVpnSettings(settings.getSavedOperatingMode(), domains.getText().toString(), settings.getSavedDnsResolverAddress(), settings.getSavedBlockedApplicationPackages());
            showSettingsSavedMessage();
        });
    }
}
