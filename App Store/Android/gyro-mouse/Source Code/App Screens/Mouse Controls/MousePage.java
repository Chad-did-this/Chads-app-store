package com.chad.gyromouse.screen;

import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.chad.gyromouse.connection.BluetoothMouse;

public final class MousePage {
    public interface HoldAction {
        void changed(boolean held);
    }

    private final ScreenWidgets widgets;
    private final BluetoothMouse mouse;
    private final boolean continuous;
    private final HoldAction clutch;
    private final Runnable recenter;
    private final Runnable settings;
    private final Runnable home;
    private TextView aimStatus;





    public MousePage(ScreenWidgets widgets, BluetoothMouse mouse, boolean continuous,
                     HoldAction clutch, Runnable recenter, Runnable settings, Runnable home) {
        this.widgets = widgets;
        this.mouse = mouse;
        this.continuous = continuous;
        this.clutch = clutch;
        this.recenter = recenter;
        this.settings = settings;
        this.home = home;
    }





    public void show() {
        LinearLayout root = widgets.page(false);
        root.addView(widgets.label(continuous ? "Continuous Turn" : "Relative Aim", 24));
        aimStatus = widgets.label("Aim active", 16);
        root.addView(aimStatus);

        Button reposition = holdButton("Hold to reposition", clutch);
        root.addView(reposition, new LinearLayout.LayoutParams(-1, widgets.dp(100)));

        if (continuous) {
            root.addView(widgets.button("Set neutral position", recenter));
        }

        widgets.row(root, holdButton("Left click", held -> mouse.setButton(1, held)),
                holdButton("Right click", held -> mouse.setButton(2, held)));

        widgets.row(root, widgets.button("Scroll up", () -> mouse.scroll(1)),
                widgets.button("Scroll down", () -> mouse.scroll(-1)));

        widgets.row(root, widgets.button("Settings", settings), widgets.button("Back to Home", home));
    }





    public void showClutch(boolean held) {
        aimStatus.setText(held ? "Aim paused — reposition phone" : "Aim active");
    }





    private Button holdButton(String title, HoldAction action) {
        Button button = widgets.button(title, () -> {});
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    view.setPressed(true);
                    action.changed(true);
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    action.changed(false);
                    view.setPressed(false);
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) view.performClick();
                    return true;

                default:
                    return true;
            }
        });
        return button;
    }
}
