package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;

public final class HomePage {
    private final ApplicationPageWidgets widgets;
    private final Runnable start, quickStart, resume;
    private final boolean hasSaved;

    public HomePage(ApplicationPageWidgets widgets, Runnable start, Runnable quickStart, boolean hasSaved, Runnable resume) {
        this.widgets = widgets;
        this.start = start;
        this.quickStart = quickStart;
        this.hasSaved = hasSaved;
        this.resume = resume;
    }

    public void show() {
        LinearLayout root = widgets.page(true);
        if (resume != null) root.addView(widgets.button("Resume", resume));
        if (hasSaved) root.addView(widgets.button("Quick Start", quickStart));
        root.addView(widgets.button("Start Mouse", start));
        root.addView(widgets.button("Kill and Restart App", () -> AppProcessRestartActivity.request(widgets.activity())));
    }
}
