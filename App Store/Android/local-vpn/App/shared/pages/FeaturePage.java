package com.chads.localvpn.shared.pages;

import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.chads.localvpn.ui.MainActivity;
import com.chads.localvpn.data.SavedVpnSettings;

public abstract class FeaturePage {
    protected final MainActivity host;
    protected final SavedVpnSettings settings;
    protected LinearLayout root;

    protected FeaturePage(MainActivity host) {
        this.host = host;
        this.settings = host.getSavedVpnSettings();
    }

    public abstract String getPageTitle();
    protected abstract void buildPageContent();
    public void refreshDisplayedPageData() {}

    public final void attachPageToContentLayout(LinearLayout layout) {
        root = layout;
        addTextLabel(getPageTitle(), 26);
        buildPageContent();
    }

    protected TextView addTextLabel(String labelText, int textSize) {

        TextView textLabel = new TextView(host);

        textLabel.setText(labelText);
        textLabel.setTextSize(textSize);
        textLabel.setPadding(0, 12, 0, 8);

        root.addView(textLabel);

        return textLabel;
    }

    protected void addActionButton(String buttonLabel, Runnable onButtonPressed) {

        Button actionButton = new Button(host);

        actionButton.setText(buttonLabel);
        actionButton.setOnClickListener(clickedView -> onButtonPressed.run());

        root.addView(actionButton);
    }

    protected EditText addEditableTextField(String initialFieldText, boolean isSingleLineField) {

        EditText editableTextField = new EditText(host);

        editableTextField.setSingleLine(isSingleLineField);

        if (!isSingleLineField) {
            editableTextField.setMinLines(3);
        }

        editableTextField.setText(initialFieldText);

        root.addView(editableTextField);

        return editableTextField;
    }

    protected void showSettingsSavedMessage() {
        Toast.makeText(host, "Saved. Restart VPN to apply rules.", Toast.LENGTH_SHORT).show();
    }

    protected void showUserMessage(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }
}
