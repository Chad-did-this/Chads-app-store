package com.chad.gyromouse.screen;

import android.widget.LinearLayout;

public final class HomePage {
    private final ScreenWidgets widgets;
    private final Runnable start;





    public HomePage(ScreenWidgets widgets, Runnable start) {
        this.widgets = widgets;
        this.start = start;
    }





    public void show() {
        LinearLayout root = widgets.page(true);
        root.addView(widgets.button("Start Mouse", start));
    }
}
