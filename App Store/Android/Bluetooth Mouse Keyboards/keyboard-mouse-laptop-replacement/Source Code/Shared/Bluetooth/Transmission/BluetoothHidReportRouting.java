package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import com.chad.laptopreplacement.reports.MouseHidReportEncoder;
import com.chad.laptopreplacement.transmission.MouseReportTransmissionController;

final class BluetoothHidReportRouting {
    static void refreshOutput(BluetoothMouseAndKeyboardController owner) {
        final BluetoothHidDevice device = owner.hid;
        final BluetoothDevice receiver = owner.host;
        final boolean bootMode = owner.boot;
        owner.keyboard.setTarget(!bootMode && owner.registered && device != null && receiver != null
                ? bytes -> owner.transport.send(device, receiver, 2, bytes) : null);
        if (!owner.registered || device == null || receiver == null) {
            owner.output.setTarget(null);
            return;
        }
        owner.output.setTarget(new MouseReportTransmissionController.Target() {
            public boolean send(int mask,int x,int y,int wheel) {
                boolean sent=owner.transport.send(device,receiver,bootMode?0:1,MouseHidReportEncoder.encode(mask,x,y,wheel,bootMode));
                if(x!=0 || y!=0) {
                    if(sent) owner.acceptedReports.incrementAndGet();
                    else owner.failedReports.incrementAndGet();
                }
                return sent;
            }

            public boolean sendPan(int ticks) {
                return !bootMode && owner.transport.send(device,receiver,3,MouseHidReportEncoder.encodePan(ticks));
            }
        });
        owner.output.enqueue(owner.buttons.current(),0,0,0,true);
    }





    static void clearOutput(BluetoothMouseAndKeyboardController owner) {
        owner.keyboard.setTarget(null);
        owner.buttons.clear();
        owner.output.setTarget(null);
    }





    static void releaseBeforeDisconnect(BluetoothMouseAndKeyboardController owner) {
        owner.keyboard.releaseBeforeDisconnect();
        owner.buttons.clear();
        owner.output.releaseAndClear();
    }
}
