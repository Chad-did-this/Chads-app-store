package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class ApplicationPageWidgets {
    private final Activity activity;





    public ApplicationPageWidgets(Activity activity) {
        this.activity = activity;
    }





    public Activity activity() {
        return activity;
    }





    public int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }





    public LinearLayout page(boolean centered) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(16, 20, 27));
        root.setPadding(dp(16), dp(16), dp(16), dp(16));
        if (centered) root.setGravity(Gravity.CENTER_VERTICAL);

        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                view.setPadding(dp(16) + bars.left, dp(16) + bars.top,
                        dp(16) + bars.right, dp(16) + bars.bottom);
                return insets;
            });
        }

        scroll.addView(root);
        activity.setContentView(scroll);
        return root;
    }





    public TextView label(String text, int size) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(Color.WHITE);
        view.setTextSize(size);
        view.setPadding(0, dp(8), 0, dp(8));
        return view;
    }





    public Button button(String text, Runnable action) {
        Button view = new Button(activity);
        view.setText(text);
        view.setAllCaps(false);
        view.setMinHeight(dp(56));
        view.setOnClickListener(v -> action.run());
        return view;
    }





    public void row(LinearLayout root, Button... buttons) {
        LinearLayout row = new LinearLayout(activity);

        for (Button button : buttons) {
            row.addView(button, new LinearLayout.LayoutParams(0, dp(60), 1));
        }

        root.addView(row);
    }
}
