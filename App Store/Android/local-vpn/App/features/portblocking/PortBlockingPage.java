package com.chads.localvpn.features.portblocking;

import android.widget.EditText;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.shared.rules.IpAndPortBlockingRuleEditor;
import com.chads.localvpn.ui.MainActivity;

public final class PortBlockingPage extends FeaturePage {

    private static final boolean IS_PORT_RULE_EDITOR = true;
    private static final boolean IS_SINGLE_LINE_INPUT = false;

    public PortBlockingPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Port Blocking";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Applies in Full Traffic mode only.", BODY_TEXT_SIZE_SP);

        addTextLabel("Destination ports (one per line, 1–65535)", HELP_TEXT_SIZE_SP);

        EditText portBlockingRulesInput = createPortBlockingRulesInput();

        addActionButton("Save rules", () -> saveEnteredPortBlockingRules(portBlockingRulesInput));
    }

    private EditText createPortBlockingRulesInput() {

        String savedPortBlockingRules = IpAndPortBlockingRuleEditor.extractRulesForSelectedBlockingType(
            savedVpnSettings.getSavedIpAndPortBlockingRules(), IS_PORT_RULE_EDITOR);

        EditText portBlockingRulesInput = addEditableTextField(savedPortBlockingRules, IS_SINGLE_LINE_INPUT);

        portBlockingRulesInput.setHint("443");

        return portBlockingRulesInput;
    }

    private void saveEnteredPortBlockingRules(EditText portBlockingRulesInput) {

        try {

            String updatedCombinedBlockingRules = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType(
                savedVpnSettings.getSavedIpAndPortBlockingRules(),
                portBlockingRulesInput.getText().toString(),
                IS_PORT_RULE_EDITOR);

            savedVpnSettings.saveIpAndPortBlockingRules(updatedCombinedBlockingRules);

            showSettingsSavedMessage();

        } catch (IllegalArgumentException invalidBlockingRule) {

            showUserMessage(invalidBlockingRule.getMessage());
        }
    }
}
