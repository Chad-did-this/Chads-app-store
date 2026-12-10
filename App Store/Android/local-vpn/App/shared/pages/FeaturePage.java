package com.chads.localvpn.shared.pages;

import android.widget.*;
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

    protected TextView label(String text, int size) {
        TextView view = new TextView(host);
        view.setText(text);
        view.setTextSize(size);
        view.setPadding(0, 12, 0, 8);
        root.addView(view);
        return view;
    }

    protected void button(String title, Runnable action) {
        Button button = new Button(host);
        button.setText(title);
        button.setOnClickListener(view -> action.run());
        root.addView(button);
    }

    protected EditText field(String text, boolean singleLine) {
        EditText input = new EditText(host);
        input.setSingleLine(singleLine);
        if (!singleLine) input.setMinLines(3);
        input.setText(text);
        root.addView(input);
        return input;
    }

    protected void showSettingsSavedMessage() {
        Toast.makeText(host, "Saved. Restart VPN to apply rules.", Toast.LENGTH_SHORT).show();
    }

    protected void message(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }
}
