package com.chads.localvpn.features.portblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.portBlockingRulesInput.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class PortBlockingPage extends FeaturePage {
    public PortBlockingPage(MainActivity host) { super(host); }
    @Override
    public String getPageTitle() {

        return "Port Blocking";
    }

    @Override
    protected void buildPageContent() {
        addTextLabel("Applies in Full Traffic mode only.", 16);
        addTextLabel("Destination ports (one per line, 1–65535)", 14);
        EditText portBlockingRulesInput = addEditableTextField(IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(), true), false);
        portBlockingRulesInput.setHint("443");
        addActionButton("Save rules", () -> {
            try {
                String updatedCombinedBlockingRules = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(settings.getSavedIpAndPortBlockingRules(),
                    portBlockingRulesInput.getText().toString(), true);
                settings.saveIpAndPortBlockingRules(updatedCombinedBlockingRules);
                showSettingsSavedMessage();
            } catch (IllegalArgumentException error) {
                showUserMessage(error.getMessage());
            }
        });
    }
}
