package com.chads.localvpn.features.appfirewall;

import android.widget.TextView;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;
import java.util.Set;

public final class AppFirewallPage extends FeaturePage {

    public AppFirewallPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "App Firewall";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Applies only in App Firewall mode. Blocks all routed traffic from selected launcher apps; other apps bypass "
            + "the VPN.", BODY_TEXT_SIZE_SP);

        TextView selectedApplicationCountLabel = addTextLabel(
            savedVpnSettings.getSavedBlockedApplicationPackages().size() + " apps selected", BODY_TEXT_SIZE_SP);

        addActionButton("Choose apps to block", () -> showBlockedApplicationPicker(selectedApplicationCountLabel));
    }

    private void showBlockedApplicationPicker(TextView selectedApplicationCountLabel) {

        InstalledAppPicker.showInstalledApplicationPicker(
            hostActivity,
            savedVpnSettings.getSavedBlockedApplicationPackages(),
            selectedBlockedApplicationPackages -> saveSelectedBlockedApplications(
                selectedBlockedApplicationPackages, selectedApplicationCountLabel));
    }

    private void saveSelectedBlockedApplications(Set<String> selectedBlockedApplicationPackages,
            TextView selectedApplicationCountLabel) {

        savedVpnSettings.saveVpnSettings(
            savedVpnSettings.getSavedOperatingMode(),
            savedVpnSettings.getSavedDomainBlockingRules(),
            savedVpnSettings.getSavedDnsResolverAddress(),
            selectedBlockedApplicationPackages);

        selectedApplicationCountLabel.setText(selectedBlockedApplicationPackages.size() + " apps selected");

        showSettingsSavedMessage();
    }
}
