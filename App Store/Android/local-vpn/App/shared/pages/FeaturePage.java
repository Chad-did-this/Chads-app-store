package com.chads.localvpn.shared.pages;

import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.chads.localvpn.ui.MainActivity;
import com.chads.localvpn.data.SavedVpnSettings;

public abstract class FeaturePage {

    private static final int PAGE_TITLE_TEXT_SIZE_SP = 26;
    private static final int LABEL_TOP_PADDING_PIXELS = 12;
    private static final int LABEL_BOTTOM_PADDING_PIXELS = 8;
    private static final int MINIMUM_MULTILINE_INPUT_ROWS = 3;

    protected static final int LOG_ENTRY_TEXT_SIZE_SP = 13;
    protected static final int HELP_TEXT_SIZE_SP = 14;
    protected static final int BODY_TEXT_SIZE_SP = 16;
    protected static final int STATUS_TEXT_SIZE_SP = 18;
    protected static final int SECTION_HEADING_TEXT_SIZE_SP = 20;

    protected final MainActivity hostActivity;
    protected final SavedVpnSettings savedVpnSettings;
    protected LinearLayout pageContentLayout;

    protected FeaturePage(MainActivity hostActivity) {

        this.hostActivity = hostActivity;
        this.savedVpnSettings = hostActivity.getSavedVpnSettings();
    }

    public abstract String getPageTitle();
    protected abstract void buildPageContent();
    public void refreshDisplayedPageData() {}

    public final void attachPageToContentLayout(LinearLayout contentLayoutToAttach) {

        pageContentLayout = contentLayoutToAttach;
        addTextLabel(getPageTitle(), PAGE_TITLE_TEXT_SIZE_SP);
        buildPageContent();
    }

    protected TextView addTextLabel(String labelText, int textSizeSp) {

        TextView textLabel = new TextView(hostActivity);

        textLabel.setText(labelText);
        textLabel.setTextSize(textSizeSp);
        textLabel.setPadding(0, LABEL_TOP_PADDING_PIXELS, 0, LABEL_BOTTOM_PADDING_PIXELS);

        pageContentLayout.addView(textLabel);

        return textLabel;
    }

    protected void addActionButton(String buttonLabel, Runnable onButtonPressed) {

        Button actionButton = new Button(hostActivity);

        actionButton.setText(buttonLabel);
        actionButton.setOnClickListener(clickedView -> onButtonPressed.run());

        pageContentLayout.addView(actionButton);
    }

    protected EditText addEditableTextField(String initialFieldText, boolean isSingleLineField) {

        EditText editableTextField = new EditText(hostActivity);

        editableTextField.setSingleLine(isSingleLineField);

        if (!isSingleLineField) {
            editableTextField.setMinLines(MINIMUM_MULTILINE_INPUT_ROWS);
        }

        editableTextField.setText(initialFieldText);

        pageContentLayout.addView(editableTextField);

        return editableTextField;
    }

    protected void showSettingsSavedMessage() {

        Toast.makeText(hostActivity, "Saved. Restart VPN to apply rules.", Toast.LENGTH_SHORT).show();
    }

    protected void showUserMessage(String messageText) {

        Toast.makeText(hostActivity, messageText, Toast.LENGTH_LONG).show();
    }
}
