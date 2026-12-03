package com.networkintelligence.app.shared.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;

public final class PageView {
    public static final int BG = 0xff101925, PANEL = 0xff1b2939, INK = 0xffedf5ff, MUTED = 0xffa8bbce, MINT = 0xff67e8be;
    private final Activity context;
    private LinearLayout body;
    private TextView status;

    public PageView(Activity context) { this.context = context; }
    public void attach(LinearLayout body, TextView status) { this.body = body; this.status = status; }
    public Activity context() { return context; }
    public void add(View item) { body.addView(item); }
    public void add(View item, LinearLayout.LayoutParams params) { body.addView(item, params); }
    public void status(String message) { status.setText(message); }

    public int dp(float n) { return (int)(n * context.getResources().getDisplayMetrics().density + .5f); }
    public TextView label(String s, int size, int color) { TextView v = new TextView(context); v.setText(s); v.setTextSize(size); v.setTextColor(color); v.setTextIsSelectable(true); return v; }
    public GradientDrawable background(int color) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(14)); return d; }
    public Button button(String text, Runnable action) { Button b = new Button(context); b.setText(text); b.setAllCaps(false); b.setTextColor(MINT); b.setOnClickListener(v -> action.run()); return b; }
    public void section(String title, String content) {
        LinearLayout box = new LinearLayout(context); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16),dp(14),dp(16),dp(14)); box.setBackground(background(PANEL));
        TextView heading = label(title,17,INK); heading.setTypeface(null,Typeface.BOLD); box.addView(heading); TextView detail = label(content,14,MUTED); detail.setPadding(0,dp(8),0,0); detail.setLineSpacing(dp(3),1); box.addView(detail);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.bottomMargin = dp(10); body.addView(box,p);
    }



}
