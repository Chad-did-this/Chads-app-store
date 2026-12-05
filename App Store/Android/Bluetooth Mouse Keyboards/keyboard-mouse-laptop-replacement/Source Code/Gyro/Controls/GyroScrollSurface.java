package com.chad.laptopreplacement.screen;

import android.graphics.Color;
import android.widget.Button;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

final class GyroScrollSurface {
    static Button create(ApplicationPageWidgets widgets, BluetoothMouseAndKeyboardController mouse) {
        Button scroll = widgets.button("Scroll", () -> {});
        scroll.setBackgroundColor(Color.rgb(29,40,55));
        scroll.setTextColor(Color.WHITE);
        scroll.setOnTouchListener(new GyroVerticalScrollGesture(mouse, widgets.dp(18)));
        return scroll;
    }
}
