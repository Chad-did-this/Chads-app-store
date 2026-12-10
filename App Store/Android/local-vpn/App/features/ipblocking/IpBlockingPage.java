package com.chads.localvpn.features.ipblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.rules.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class IpBlockingPage extends FeaturePage {
    public IpBlockingPage(MainActivity host) { super(host); }
    @Override
    public String title() {

        return "IP Blocking";
    }

    @Override
    protected void build() {
        label("Applies in Full Traffic mode only.", 16);
        label("Destination IP addresses (one per line)", 14);
        EditText rules = field(IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(), false), false);
        rules.setHint("192.0.2.10");
        button("Save rules", () -> {
            try {
                String updated = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(),
                    rules.getText().toString(), false);
                settings.saveIpAndPortBlockingRules(updated);
                showSettingsSavedMessage();
            } catch (IllegalArgumentException error) {
                message(error.getMessage());
            }
        });
    }
}
