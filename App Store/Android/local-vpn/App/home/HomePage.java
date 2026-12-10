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
    private TextView status;

    public HomePage(MainActivity host) { super(host); }

    @Override
    public String title() {

        return "Local VPN";
    }

    @Override
    protected void build() {
        status = label("", 18);
        label("Operating mode (choose one)", 18);

        RadioGroup modes = new RadioGroup(host);
        RadioButton full = mode(modes, "Full traffic (experimental)");
        RadioButton dns = mode(modes, "DNS filter");
        RadioButton firewall = mode(modes, "App firewall");
        root.addView(modes);
        String selected = settings.getSavedOperatingMode();
        if ("firewall".equals(selected)) modes.check(firewall.getId());
        else if ("dns".equals(selected)) modes.check(dns.getId());
        else if ("full".equals(selected)) modes.check(full.getId());
        else label("Saved mode is invalid. Choose a mode before starting.", 14);
        modes.setOnCheckedChangeListener((group, id) -> {
            host.controller().selectMode(id == firewall.getId() ? "firewall"
                : id == dns.getId() ? "dns" : "full");
            refresh();
        });

        button("Start VPN", () -> host.controller().start());
        button("Stop VPN", () -> host.controller().stop());
        label("Mode and rule changes require a stop and restart. Opening a page does not change the active mode.", 14);

        label("Network controls", 20);
        button("Domain Blocking", () -> host.open(new DomainBlockingPage(host)));
        button("IP Blocking", () -> host.open(new IpBlockingPage(host)));
        button("Port Blocking", () -> host.open(new PortBlockingPage(host)));
        button("App Firewall", () -> host.open(new AppFirewallPage(host)));
        button("DNS Manager", () -> host.open(new DnsManagerPage(host)));

        label("Monitoring", 20);
        button("Data Usage", () -> host.open(new DataUsagePage(host)));
        button("Activity Log", () -> host.open(new ActivityLogPage(host)));

        label("Engine and settings", 20);
        button("Full Traffic / Local Proxy", () -> host.open(new FullTrafficPage(host)));
        button("Android VPN Settings", () -> host.startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS)));
        label("Experimental. Do not rely on this app as a trusted firewall until device testing is complete.", 14);
    }

    private RadioButton mode(RadioGroup group, String title) {
        RadioButton button = new RadioButton(host);
        button.setId(View.generateViewId());
        button.setText(title);
        group.addView(button);
        return button;
    }

    @Override
    public void refresh() {
        status.setText(VpnRuntimeStatus.snapshot().message + "\nConfigured mode: " + settings.getSavedOperatingMode()
            + "\nAllowed events: " + VpnSessionStatistics.allowedEventCount.get()
            + " | Blocked events: " + VpnSessionStatistics.blockedEventCount.get());
    }
}
