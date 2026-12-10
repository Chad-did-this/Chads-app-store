package com.chads.localvpn.features.ipblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.ipBlockingRulesInput.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class IpBlockingPage extends FeaturePage {
    public IpBlockingPage(MainActivity host) { super(host); }
    @Override
    public String getPageTitle() {

        return "IP Blocking";
    }

    @Override
    protected void buildPageContent() {
        addTextLabel("Applies in Full Traffic mode only.", 16);
        addTextLabel("Destination IP addresses (one per line)", 14);
        EditText ipBlockingRulesInput = addEditableTextField(IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(), false), false);
        ipBlockingRulesInput.setHint("192.0.2.10");
        addActionButton("Save rules", () -> {
            try {
                String updatedCombinedBlockingRules = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(),
                    ipBlockingRulesInput.getText().toString(), false);
                settings.saveIpAndPortBlockingRules(updatedCombinedBlockingRules);
                showSettingsSavedMessage();
            } catch (IllegalArgumentException error) {
                showUserMessage(error.getMessage());
            }
        });
    }
}
