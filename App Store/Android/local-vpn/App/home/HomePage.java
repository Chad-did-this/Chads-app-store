package com.chads.localvpn.home;

import android.content.Intent;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;
import com.chads.localvpn.features.domainblocking.DomainBlockingPage;
import com.chads.localvpn.features.ipblocking.IpBlockingPage;
import com.chads.localvpn.features.portblocking.PortBlockingPage;
import com.chads.localvpn.features.appfirewall.AppFirewallPage;
import com.chads.localvpn.features.dnsmanager.DnsManagerPage;
import com.chads.localvpn.features.datausage.DataUsagePage;
import com.chads.localvpn.features.activitylog.ActivityLogPage;
import com.chads.localvpn.features.fulltraffic.FullTrafficPage;

public final class HomePage extends FeaturePage {

    private TextView vpnStatusTextLabel;

    public HomePage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Local VPN";
    }

    @Override
    protected void buildPageContent() {

        vpnStatusTextLabel = addTextLabel("", STATUS_TEXT_SIZE_SP);

        addOperatingModeSelection();

        addVpnStartAndStopControls();

        addNetworkFeatureNavigation();

        addMonitoringFeatureNavigation();

        addEngineAndAndroidSettingsNavigation();
    }

    private void addOperatingModeSelection() {

        addTextLabel("Operating mode (choose one)", STATUS_TEXT_SIZE_SP);

        RadioGroup operatingModeChoices = new RadioGroup(hostActivity);
        RadioButton fullTrafficChoice = createOperatingModeChoice(operatingModeChoices, "Full traffic (experimental)");
        RadioButton dnsFilterChoice = createOperatingModeChoice(operatingModeChoices, "DNS filter");
        RadioButton appFirewallChoice = createOperatingModeChoice(operatingModeChoices, "App firewall");

        pageContentLayout.addView(operatingModeChoices);

        String savedOperatingMode = savedVpnSettings.getSavedOperatingMode();

        if (VpnOperatingMode.FIREWALL.savedModeValue.equals(savedOperatingMode)) {

            operatingModeChoices.check(appFirewallChoice.getId());

        } else if (VpnOperatingMode.DNS.savedModeValue.equals(savedOperatingMode)) {

            operatingModeChoices.check(dnsFilterChoice.getId());

        } else if (VpnOperatingMode.FULL.savedModeValue.equals(savedOperatingMode)) {

            operatingModeChoices.check(fullTrafficChoice.getId());

        } else {

            addTextLabel("Saved mode is invalid. Choose a mode before starting.", HELP_TEXT_SIZE_SP);
        }

        operatingModeChoices.setOnCheckedChangeListener((radioGroup, selectedButtonId) -> {

            String selectedOperatingMode = getSelectedOperatingModeValue(
                selectedButtonId, appFirewallChoice.getId(), dnsFilterChoice.getId());

            hostActivity.getVpnController().saveSelectedOperatingMode(selectedOperatingMode);

            refreshDisplayedPageData();
        });
    }

    private String getSelectedOperatingModeValue(int selectedButtonId, int firewallButtonId, int dnsFilterButtonId) {

        if (selectedButtonId == firewallButtonId) {
            return VpnOperatingMode.FIREWALL.savedModeValue;
        }

        if (selectedButtonId == dnsFilterButtonId) {
            return VpnOperatingMode.DNS.savedModeValue;
        }

        return VpnOperatingMode.FULL.savedModeValue;
    }

    private void addVpnStartAndStopControls() {

        addActionButton("Start VPN", () -> hostActivity.getVpnController().requestVpnStart());
        addActionButton("Stop VPN", () -> hostActivity.getVpnController().requestVpnStop());

        addTextLabel("Mode and rule changes require a stop and restart. Opening a page does not change the active mode.", HELP_TEXT_SIZE_SP);
    }

    private void addNetworkFeatureNavigation() {

        addTextLabel("Network controls", SECTION_HEADING_TEXT_SIZE_SP);

        addActionButton("Domain Blocking", () -> hostActivity.displayFeaturePage(new DomainBlockingPage(hostActivity)));
        addActionButton("IP Blocking", () -> hostActivity.displayFeaturePage(new IpBlockingPage(hostActivity)));
        addActionButton("Port Blocking", () -> hostActivity.displayFeaturePage(new PortBlockingPage(hostActivity)));
        addActionButton("App Firewall", () -> hostActivity.displayFeaturePage(new AppFirewallPage(hostActivity)));
        addActionButton("DNS Manager", () -> hostActivity.displayFeaturePage(new DnsManagerPage(hostActivity)));
    }

    private void addMonitoringFeatureNavigation() {

        addTextLabel("Monitoring", SECTION_HEADING_TEXT_SIZE_SP);

        addActionButton("Data Usage", () -> hostActivity.displayFeaturePage(new DataUsagePage(hostActivity)));
        addActionButton("Activity Log", () -> hostActivity.displayFeaturePage(new ActivityLogPage(hostActivity)));
    }

    private void addEngineAndAndroidSettingsNavigation() {

        addTextLabel("Engine and settings", SECTION_HEADING_TEXT_SIZE_SP);

        addActionButton("Full Traffic / Local Proxy", () -> hostActivity.displayFeaturePage(new FullTrafficPage(hostActivity)));
        addActionButton("Android VPN Settings", () -> hostActivity.startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS)));

        addTextLabel("Experimental. Do not rely on this app as a trusted firewall until device testing is complete.", HELP_TEXT_SIZE_SP);
    }

    private RadioButton createOperatingModeChoice(RadioGroup operatingModeChoices, String choiceLabel) {

        RadioButton operatingModeButton = new RadioButton(hostActivity);

        operatingModeButton.setId(View.generateViewId());
        operatingModeButton.setText(choiceLabel);
        operatingModeChoices.addView(operatingModeButton);

        return operatingModeButton;
    }

    @Override
    public void refreshDisplayedPageData() {

        vpnStatusTextLabel.setText(VpnRuntimeStatus.getCurrentRuntimeStatus().statusMessage + "\nConfigured mode: "
            + savedVpnSettings.getSavedOperatingMode()
            + "\nAllowed events: " + VpnSessionStatistics.allowedEventCount.get()
            + " | Blocked events: " + VpnSessionStatistics.blockedEventCount.get());
    }
}
