package com.chad.gyromouse.screen;

import android.graphics.Color;
import android.widget.Button;
import com.chad.gyromouse.connection.BluetoothMouse;

final class GyroScrollSurface {
    static Button create(ScreenWidgets widgets, BluetoothMouse mouse) {
        Button scroll = widgets.button("Scroll", () -> {});
        scroll.setBackgroundColor(Color.rgb(29,40,55));
        scroll.setTextColor(Color.WHITE);
        scroll.setOnTouchListener(new NaturalScroll(mouse, widgets.dp(18)));
        return scroll;
    }
}
