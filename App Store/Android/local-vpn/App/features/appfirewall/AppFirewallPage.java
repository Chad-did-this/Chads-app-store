package com.chads.localvpn.features.appfirewall;

import android.widget.TextView;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class AppFirewallPage extends FeaturePage {
    public AppFirewallPage(MainActivity host) { super(host); }
    @Override
    public String title() {

        return "App Firewall";
    }

    @Override
    protected void build() {
        label("Applies only in App Firewall mode. Blocks all routed traffic from selected launcher apps; other apps bypass the VPN.", 16);
        TextView selectedApplicationCountLabel = label(settings.getSavedBlockedApplicationPackages().size() + " apps selected", 16);
        button("Choose apps to block", () -> InstalledAppPicker.show(host, settings.getSavedBlockedApplicationPackages(), selectedBlockedApplicationPackages -> {
            settings.saveVpnSettings(settings.getSavedOperatingMode(), settings.getSavedDomainBlockingRules(), settings.getSavedDnsResolverAddress(), selectedBlockedApplicationPackages);
            selectedApplicationCountLabel.setText(selectedBlockedApplicationPackages.size() + " apps selected");
            showSettingsSavedMessage();
        }));
    }
}
