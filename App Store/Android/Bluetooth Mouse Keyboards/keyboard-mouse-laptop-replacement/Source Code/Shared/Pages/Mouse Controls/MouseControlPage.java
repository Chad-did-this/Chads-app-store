package com.chad.laptopreplacement.screen;

import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.touch.TrackpadView;

public final class MouseControlPage {
    public interface HoldAction { void changed(boolean held); }
    private final ApplicationPageWidgets widgets;
    private final BluetoothMouseAndKeyboardController mouse;
    private final HoldAction clutch;
    private final Runnable settings, home, modes, voice, history, shortcuts;
    private final boolean relative;
    private final float trackpadSensitivity;
    private Button reposition;
    private TextView gyroStatus;
    private View pad;
    private boolean active;

    public MouseControlPage(ApplicationPageWidgets widgets, BluetoothMouseAndKeyboardController mouse, HoldAction clutch, Runnable settings,
                     Runnable home, Runnable modes, Runnable voice, Runnable history, Runnable shortcuts, boolean relative, float trackpadSensitivity) {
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
        this.trackpadSensitivity=trackpadSensitivity;
    }

    public void show() {
        active = true;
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
        pad = relative ? GyroScrollSurface.create(widgets, mouse) : new TrackpadView(widgets.activity(), mouse);
        if (pad instanceof TrackpadView) ((TrackpadView)pad).sensitivity(trackpadSensitivity);
        root.addView(pad, new LinearLayout.LayoutParams(-1,0,relative ? 5 : 7));
        if (relative) {
            gyroStatus = widgets.label("Gyroscope: waiting for readings",12);
            gyroStatus.setMinLines(3);
            gyroStatus.setMaxLines(3);
            root.addView(gyroStatus,new LinearLayout.LayoutParams(-1,widgets.dp(76)));
            reposition = PressAndHoldButton.create(widgets, "Hold to reposition", held -> { if (active) clutch.changed(held); });
            root.addView(reposition, new LinearLayout.LayoutParams(-1,widgets.dp(52)));
        }
        LinearLayout clicks = new LinearLayout(widgets.activity());
        clicks.addView(PressAndHoldButton.create(widgets, "Left", held -> { if (active) mouse.setButton(1,held); }), new LinearLayout.LayoutParams(0,-1,1));
        clicks.addView(PressAndHoldButton.create(widgets, "Right", held -> { if (active) mouse.setButton(2,held); }), new LinearLayout.LayoutParams(0,-1,1));
        root.addView(clicks,new LinearLayout.LayoutParams(-1,0,4));
        LinearLayout nav = new LinearLayout(widgets.activity());
        nav.addView(widgets.button("Home",home), new LinearLayout.LayoutParams(0,-1,1));
        nav.addView(widgets.button("Mode",modes), new LinearLayout.LayoutParams(0,-1,1));
        nav.addView(widgets.button("Settings",settings), new LinearLayout.LayoutParams(0,-1,1));
        nav.addView(widgets.button("Restart",() -> AppProcessRestartActivity.request(widgets.activity())),new LinearLayout.LayoutParams(0,-1,1));
        root.addView(nav,new LinearLayout.LayoutParams(-1,widgets.dp(56)));
        VoiceAndKeyboardShortcutButtons.add(frame, widgets, voice, history, shortcuts);
        widgets.activity().setContentView(frame);
        frame.requestApplyInsets();
    }

    public void deactivate() {
        if (!active) return;
        active = false;
        if (pad instanceof TrackpadView) ((TrackpadView)pad).deactivate();
        else if (pad != null) pad.setOnTouchListener((v,e) -> true);
    }



    public void showGyroStatus(String status) {
        if (active && gyroStatus != null) gyroStatus.setText(status);
    }





    public void showClutch(boolean held) {
        if(reposition!=null) reposition.setText(held ? "Paused" : "Hold to reposition");
    }

}
