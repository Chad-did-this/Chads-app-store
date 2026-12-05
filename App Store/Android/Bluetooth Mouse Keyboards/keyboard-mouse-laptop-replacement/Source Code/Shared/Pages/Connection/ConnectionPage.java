package com.chad.laptopreplacement.screen;

import android.widget.LinearLayout;

public final class ConnectionPage {
    private final ApplicationPageWidgets widgets;
    private final Runnable home;
    private final Runnable start;
    private final Runnable discover;
    private final Runnable choose;
    private final Runnable cancel;





    public ConnectionPage(ApplicationPageWidgets widgets, Runnable home, Runnable start,
                          Runnable discover, Runnable choose, Runnable cancel) {
        this.widgets = widgets;
        this.home = home;
        this.start = start;
        this.discover = discover;
        this.choose = choose;
        this.cancel = cancel;
    }





    public void show(boolean ready, boolean pending, String status) {
        LinearLayout root = widgets.page(true);
        root.addView(widgets.label("Connect Mouse", 26));
        root.addView(widgets.label(status, 16));

        if (pending) {
            root.addView(widgets.button("Cancel connection", cancel));
        } else if (ready) {
            root.addView(widgets.button("Connect paired device", choose));
            root.addView(widgets.button("Make discoverable", discover));
        } else {
            root.addView(widgets.button("Retry Bluetooth", start));
        }

        root.addView(widgets.button("Back to Home", home));
    }
}
