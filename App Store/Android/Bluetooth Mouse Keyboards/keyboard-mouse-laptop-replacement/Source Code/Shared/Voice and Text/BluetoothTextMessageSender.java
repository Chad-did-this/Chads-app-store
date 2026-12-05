package com.chad.laptopreplacement.screen;

import android.widget.Toast;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

final class BluetoothTextMessageSender {
    private final ApplicationPageWidgets widgets;
    private final BluetoothMouseAndKeyboardController mouse;

    BluetoothTextMessageSender(ApplicationPageWidgets widgets,BluetoothMouseAndKeyboardController mouse) {
        this.widgets=widgets;
        this.mouse=mouse;
    }



    boolean type(String value) {
        String text=value.replace('’','\'').replace('‘','\'').replace('“','"').replace('”','"').replace('—','-').replace('–','-');
        boolean accepted=mouse.typeText(text);
        Toast.makeText(widgets.activity(),accepted?"Typing queued":"Unable to type: check connection, queue capacity or US keyboard characters",Toast.LENGTH_LONG).show();
        return accepted;
    }
}
