package com.chads.localvpn.features.dnsmanager;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class DnsManagerPage extends FeaturePage {
    public DnsManagerPage(MainActivity host) { super(host); }
    @Override public String title() { return "DNS Manager"; }

    @Override protected void build() {
        label("Applies in Full Traffic and DNS Filter modes. Upstream DNS is unencrypted UDP.", 16);
        label("IPv4 DNS resolver", 14);
        EditText resolver = field(settings.resolver(), true);
        button("Save resolver", () -> {
            String value = resolver.getText().toString().trim();
            String[] parts = value.split("\\.", -1);
            if (parts.length != 4) { message("Enter a valid IPv4 address"); return; }
            for (String part : parts) {
                if (!part.matches("[0-9]{1,3}") || Integer.parseInt(part) > 255) {
                    message("Enter a valid IPv4 address");
                    return;
                }
            }
            settings.save(settings.mode(), settings.domains(), value, settings.apps());
            saved();
        });
    }
}
