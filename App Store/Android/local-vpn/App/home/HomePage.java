package com.chads.localvpn.home;

import android.content.Intent;
import android.view.View;
import android.widget.*;
import com.chads.localvpn.data.VpnSessionStatistics;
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
    private TextView vpnStatusText;

    public HomePage(MainActivity host) { super(host); }

    @Override
    public String getPageTitle() {

        return "Local VPN";
    }

    @Override
    protected void buildPageContent() {

        vpnStatusText = addTextLabel("", 18);

        addOperatingModeSelection();

        addVpnStartAndStopControls();

        addNetworkFeatureNavigation();

        addMonitoringFeatureNavigation();

        addEngineAndAndroidSettingsNavigation();
    }

    private void addOperatingModeSelection() {

        addTextLabel("Operating mode (choose one)", 18);

        RadioGroup operatingModeChoices = new RadioGroup(host);
        RadioButton fullTrafficChoice = createOperatingModeChoice(operatingModeChoices, "Full traffic (experimental)");
        RadioButton dnsFilterChoice = createOperatingModeChoice(operatingModeChoices, "DNS filter");
        RadioButton appFirewallChoice = createOperatingModeChoice(operatingModeChoices, "App firewall");

        root.addView(operatingModeChoices);

        String savedOperatingMode = settings.getSavedOperatingMode();

        if ("firewall".equals(savedOperatingMode)) {

            operatingModeChoices.check(appFirewallChoice.getId());

        } else if ("dns".equals(savedOperatingMode)) {

            operatingModeChoices.check(dnsFilterChoice.getId());

        } else if ("full".equals(savedOperatingMode)) {

            operatingModeChoices.check(fullTrafficChoice.getId());

        } else {

            addTextLabel("Saved mode is invalid. Choose a mode before starting.", 14);
        }

        operatingModeChoices.setOnCheckedChangeListener((radioGroup, selectedButtonId) -> {

            String selectedOperatingMode = selectedButtonId == appFirewallChoice.getId()
                ? "firewall" : selectedButtonId == dnsFilterChoice.getId() ? "dns" : "full";

            host.getVpnController().selectMode(selectedOperatingMode);

            refreshDisplayedPageData();
        });
    }

    private void addVpnStartAndStopControls() {

        addActionButton("Start VPN", () -> host.getVpnController().start());
        addActionButton("Stop VPN", () -> host.getVpnController().stop());

        addTextLabel("Mode and rule changes require a stop and restart. Opening a page does not change the active mode.", 14);
    }

    private void addNetworkFeatureNavigation() {

        addTextLabel("Network controls", 20);

        addActionButton("Domain Blocking", () -> host.displayFeaturePage(new DomainBlockingPage(host)));
        addActionButton("IP Blocking", () -> host.displayFeaturePage(new IpBlockingPage(host)));
        addActionButton("Port Blocking", () -> host.displayFeaturePage(new PortBlockingPage(host)));
        addActionButton("App Firewall", () -> host.displayFeaturePage(new AppFirewallPage(host)));
        addActionButton("DNS Manager", () -> host.displayFeaturePage(new DnsManagerPage(host)));
    }

    private void addMonitoringFeatureNavigation() {

        addTextLabel("Monitoring", 20);

        addActionButton("Data Usage", () -> host.displayFeaturePage(new DataUsagePage(host)));
        addActionButton("Activity Log", () -> host.displayFeaturePage(new ActivityLogPage(host)));
    }

    private void addEngineAndAndroidSettingsNavigation() {

        addTextLabel("Engine and settings", 20);

        addActionButton("Full Traffic / Local Proxy", () -> host.displayFeaturePage(new FullTrafficPage(host)));
        addActionButton("Android VPN Settings", () -> host.startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS)));

        addTextLabel("Experimental. Do not rely on this app as a trusted firewall until device testing is complete.", 14);
    }

    private RadioButton createOperatingModeChoice(RadioGroup operatingModeChoices, String choiceLabel) {
        RadioButton button = new RadioButton(host);
        button.setId(View.generateViewId());
        button.setText(choiceLabel);
        operatingModeChoices.addView(button);
        return button;
    }

    @Override
    public void refreshDisplayedPageData() {
        vpnStatusText.setText(VpnRuntimeStatus.getCurrentRuntimeStatus().message + "\nConfigured mode: " + settings.getSavedOperatingMode()
            + "\nAllowed events: " + VpnSessionStatistics.allowedEventCount.get()
            + " | Blocked events: " + VpnSessionStatistics.blockedEventCount.get());
    }
}
