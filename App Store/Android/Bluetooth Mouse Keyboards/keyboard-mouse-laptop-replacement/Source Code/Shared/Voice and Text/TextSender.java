package com.chad.gyromouse.screen;

import android.widget.Toast;
import com.chad.gyromouse.connection.BluetoothMouse;

final class TextSender {
    private final ScreenWidgets widgets;
    private final BluetoothMouse mouse;

    TextSender(ScreenWidgets widgets,BluetoothMouse mouse) {
        this.widgets=widgets;
        this.mouse=mouse;
    }



    void type(String value) {
        String text=value.replace('’','\'').replace('‘','\'').replace('“','"').replace('”','"').replace('—','-').replace('–','-');
        boolean accepted=mouse.typeText(text);
        Toast.makeText(widgets.activity(),accepted?"Typing on computer":"Unable to type: reconnect or use US keyboard characters",Toast.LENGTH_LONG).show();
    }
}
