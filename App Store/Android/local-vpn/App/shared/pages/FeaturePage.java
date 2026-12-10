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
        this.settings = host.settings();
    }

    public abstract String title();
    protected abstract void build();
    public void refresh() {}

    public final void attach(LinearLayout layout) {
        root = layout;
        label(title(), 26);
        build();
    }

    protected TextView label(String labelText, int textSize) {

        TextView textLabel = new TextView(host);

        textLabel.setText(labelText);
        textLabel.setTextSize(textSize);
        textLabel.setPadding(0, 12, 0, 8);

        root.addView(textLabel);

        return textLabel;
    }

    protected void button(String buttonLabel, Runnable onButtonPressed) {

        Button actionButton = new Button(host);

        actionButton.setText(buttonLabel);
        actionButton.setOnClickListener(clickedView -> onButtonPressed.run());

        root.addView(actionButton);
    }

    protected EditText field(String initialFieldText, boolean isSingleLineField) {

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

    protected void message(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }
}
