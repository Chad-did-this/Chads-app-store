package com.chad.gyromouse.screen;

import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.touch.Trackpad;

public final class MousePage {
    public interface HoldAction { void changed(boolean held); }
    private final ScreenWidgets widgets;
    private final BluetoothMouse mouse;
    private final HoldAction clutch;
    private final Runnable settings, home, modes, voice, history, shortcuts;
    private final boolean relative;
    private Button reposition;

    public MousePage(ScreenWidgets widgets, BluetoothMouse mouse, HoldAction clutch, Runnable settings,
                     Runnable home, Runnable modes, Runnable voice, Runnable history, Runnable shortcuts, boolean relative) {
        this.widgets = widgets;
        this.mouse = mouse;
        this.clutch = clutch;
        this.settings = settings;
        this.home = home;
        this.modes = modes;
        this.voice = voice;
        this.history = history;
        this.shortcuts = shortcuts;
        this.relative = relative;
    }

    public void show() {
        FrameLayout frame = new FrameLayout(widgets.activity());
        frame.setBackgroundColor(Color.rgb(16,20,27));
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout root = new LinearLayout(widgets.activity());
        root.setOrientation(LinearLayout.VERTICAL);
        frame.addView(root, new FrameLayout.LayoutParams(-1,-1));
        View pad;
        if (relative) {
            Button scroll = widgets.button("Scroll", () -> {});
            scroll.setBackgroundColor(Color.rgb(29,40,55));
            scroll.setTextColor(Color.WHITE);
            scroll.setOnTouchListener(new NaturalScroll(mouse, widgets.dp(18)));
            pad = scroll;
        } else {
            pad = new Trackpad(widgets.activity(), mouse);
        }
        root.addView(pad, new LinearLayout.LayoutParams(-1,0,relative ? 5 : 7));
        if (relative) {
            reposition = hold("Hold to reposition", clutch);
            root.addView(reposition, new LinearLayout.LayoutParams(-1,widgets.dp(52)));
        }
        LinearLayout clicks = new LinearLayout(widgets.activity());
        clicks.addView(hold("Left", held -> mouse.setButton(1,held)), new LinearLayout.LayoutParams(0,-1,1));
        clicks.addView(hold("Right", held -> mouse.setButton(2,held)), new LinearLayout.LayoutParams(0,-1,1));
        root.addView(clicks,new LinearLayout.LayoutParams(-1,0,4));
        LinearLayout nav = new LinearLayout(widgets.activity());
        nav.addView(widgets.button("Home",home), new LinearLayout.LayoutParams(0,-1,1));
        nav.addView(widgets.button("Mode",modes), new LinearLayout.LayoutParams(0,-1,1));
        nav.addView(widgets.button("Settings",settings), new LinearLayout.LayoutParams(0,-1,1));
        root.addView(nav,new LinearLayout.LayoutParams(-1,widgets.dp(56)));
        Button red = widgets.button("Voice",voice);
        red.setBackgroundColor(Color.rgb(183,40,51));
        red.setTextColor(Color.WHITE);
        red.setOnTouchListener(new View.OnTouchListener() {
            float y;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked()==MotionEvent.ACTION_DOWN) { y=e.getY(); return true; }
                if (e.getActionMasked()==MotionEvent.ACTION_UP) {
                    if(e.getY()-y > widgets.dp(24)) history.run(); else v.performClick();
                    return true;
                }
                return true;
            }
        });
        frame.addView(red,new FrameLayout.LayoutParams(widgets.dp(82),widgets.dp(64),Gravity.TOP|Gravity.RIGHT));
        Button blue = widgets.button("Keys",shortcuts);
        blue.setBackgroundColor(Color.rgb(35,86,180));
        blue.setTextColor(Color.WHITE);
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(widgets.dp(76),widgets.dp(56),Gravity.BOTTOM|Gravity.RIGHT);
        corner.bottomMargin=widgets.dp(56);
        frame.addView(blue,corner);
        widgets.activity().setContentView(frame);
        frame.requestApplyInsets();
    }

    public void showClutch(boolean held) {
        if(reposition!=null) reposition.setText(held ? "Paused" : "Hold to reposition");
    }

    private Button hold(String name, HoldAction action) {
        Button b=widgets.button(name, () -> {});
        b.setOnTouchListener((v,e) -> {
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN) { v.setPressed(true); action.changed(true); }
            if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                action.changed(false); v.setPressed(false);
                if(e.getActionMasked()==MotionEvent.ACTION_UP) v.performClick();
            }
            return true;
        });
        return b;
    }
}
