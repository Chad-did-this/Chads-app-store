package com.chad.laptopreplacement.screen;

import android.widget.Button;
import android.view.MotionEvent;

final class PressAndHoldButton {
    static Button create(ApplicationPageWidgets widgets, String name, MouseControlPage.HoldAction action) {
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
