package com.chads.localvpn.features.ipblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.rules.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class IpBlockingPage extends FeaturePage {

    private static final boolean IS_PORT_RULE_EDITOR = false;
    private static final boolean IS_SINGLE_LINE_INPUT = false;

    public IpBlockingPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "IP Blocking";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Applies in Full Traffic mode only.", BODY_TEXT_SIZE_SP);

        addTextLabel("Destination IP addresses (one per line)", HELP_TEXT_SIZE_SP);

        EditText ipBlockingRulesInput = createIpBlockingRulesInput();

        addActionButton("Save rules", () -> saveEnteredIpBlockingRules(ipBlockingRulesInput));
    }

    private EditText createIpBlockingRulesInput() {

        String savedIpBlockingRules = IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(
            savedVpnSettings.getSavedIpAndPortBlockingRules(), IS_PORT_RULE_EDITOR);

        EditText ipBlockingRulesInput = addEditableTextField(savedIpBlockingRules, IS_SINGLE_LINE_INPUT);

        ipBlockingRulesInput.setHint("192.0.2.10");

        return ipBlockingRulesInput;
    }

    private void saveEnteredIpBlockingRules(EditText ipBlockingRulesInput) {

        try {

            String updatedCombinedBlockingRules = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(
                savedVpnSettings.getSavedIpAndPortBlockingRules(),
                ipBlockingRulesInput.getText().toString(),
                IS_PORT_RULE_EDITOR);

            savedVpnSettings.saveIpAndPortBlockingRules(updatedCombinedBlockingRules);

            showSettingsSavedMessage();

        } catch (IllegalArgumentException invalidBlockingRule) {

            showUserMessage(invalidBlockingRule.getMessage());
        }
    }
}
