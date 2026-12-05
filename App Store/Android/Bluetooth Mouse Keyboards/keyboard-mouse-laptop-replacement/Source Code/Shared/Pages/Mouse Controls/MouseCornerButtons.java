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

final class MouseCornerButtons {
    static void add(FrameLayout frame, ScreenWidgets widgets, Runnable voice, Runnable history, Runnable shortcuts) {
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
    }
}
