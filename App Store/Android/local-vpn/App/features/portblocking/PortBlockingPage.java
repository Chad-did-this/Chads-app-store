package com.chads.localvpn.features.portblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.rules.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class PortBlockingPage extends FeaturePage {
    public PortBlockingPage(MainActivity host) { super(host); }
    @Override
    public String title() {

        return "Port Blocking";
    }

    @Override
    protected void build() {
        label("Applies in Full Traffic mode only.", 16);
        label("Destination ports (one per line, 1–65535)", 14);
        EditText rules = field(IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(), true), false);
        rules.setHint("443");
        button("Save rules", () -> {
            try {
                String updated = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(),
                    rules.getText().toString(), true);
                settings.saveIpAndPortBlockingRules(updated);
                showSettingsSavedMessage();
            } catch (IllegalArgumentException error) {
                message(error.getMessage());
            }
        });
    }
}
