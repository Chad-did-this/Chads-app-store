package com.networkintelligence.app.screens.components;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.state.DiagnosticsState;

public final class AppViews {
    public static final int BACKGROUND = 0xff101925;
    public static final int PANEL = 0xff1b2939;
    public static final int TEXT = 0xffedf5ff;
    public static final int SECONDARY_TEXT = 0xffa8bbce;
    public static final int ACCENT = 0xff67e8be;

    private final Context context;
    private final LinearLayout body;


    public AppViews(Context context, LinearLayout body) {
        this.context = context;
        this.body = body;
    }


    public int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }


    public TextView label(String text, int size, int color) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTextIsSelectable(true);
        return label;
    }


    public GradientDrawable background(int color) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(14));
        return background;
    }


    public Button button(String text, boolean enabled, Runnable action) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(ACCENT);
        button.setEnabled(enabled);
        button.setOnClickListener(view -> action.run());
        return button;
    }


    public void addButton(String text, boolean enabled, Runnable action) {
        body.addView(button(text, enabled, action));
    }


    public void addSection(String title, String content) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        panel.setBackground(background(PANEL));

        TextView heading = label(title, 17, TEXT);
        heading.setTypeface(null, Typeface.BOLD);
        panel.addView(heading);

        TextView detail = label(content, 14, SECONDARY_TEXT);
        detail.setPadding(0, dp(8), 0, 0);
        detail.setLineSpacing(dp(3), 1);
        panel.addView(detail);

        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        layout.bottomMargin = dp(10);
        body.addView(panel, layout);
    }


    public void addView(View view, int height) {
        body.addView(view, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, height
        ));
    }


    public void addScanControl(DiagnosticsState state, PageActions actions) {
        if (state.scanning) {
            addButton("Cancel scan", true, actions::cancelDiagnostics);
        } else {
            addButton("Scan my Wi-Fi", !state.testingInternet, actions::requestDeviceScan);
        }
    }
}
