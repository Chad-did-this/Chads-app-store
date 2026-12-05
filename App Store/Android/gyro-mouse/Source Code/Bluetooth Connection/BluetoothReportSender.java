package com.chad.gyromouse.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import com.chad.gyromouse.reports.MouseReport;
import java.util.concurrent.atomic.AtomicLong;

final class BluetoothReportSender {
    private final AtomicLong accepted = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();

    void reset() {
        accepted.set(0);
        rejected.set(0);
    }

    boolean send(BluetoothHidDevice device, BluetoothDevice receiver, boolean boot,
                 int buttons, int x, int y, int wheel) {
        boolean sent = false;
        try {
            sent = device.sendReport(receiver, 0, MouseReport.encode(buttons, x, y, wheel, boot));
        } catch (RuntimeException ignored) {}
        if (x != 0 || y != 0) {
            if (sent) accepted.incrementAndGet();
            else rejected.incrementAndGet();
        }
        return sent;
    }

    String status() {
        return accepted.get() + " movement reports accepted | " + rejected.get() + " rejected";
    }
}
