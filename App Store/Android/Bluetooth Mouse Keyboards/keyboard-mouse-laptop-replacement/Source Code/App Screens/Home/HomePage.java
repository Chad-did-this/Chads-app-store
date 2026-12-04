package com.chad.gyromouse.screen;

import android.widget.LinearLayout;

public final class HomePage {
    private final ScreenWidgets widgets;
    private final Runnable start;
    private final Runnable quickStart;





    public HomePage(ScreenWidgets widgets, Runnable start, Runnable quickStart) {
        this.widgets = widgets;
        this.start = start;
        this.quickStart = quickStart;
    }





    public void show() {
        LinearLayout root = widgets.page(true);
        root.addView(widgets.button("Quick Start", quickStart));
        root.addView(widgets.button("Start Mouse", start));
    }
}
