package com.chad.gyromouse.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothProfile;
import com.chad.gyromouse.device.BluetoothName;
import com.chad.gyromouse.reports.MouseReport;
import java.util.Arrays;

final class BluetoothCallbacks extends BluetoothHidDevice.Callback {
    private final BluetoothMouse mouse;
    private final long attempt;

    BluetoothCallbacks(BluetoothMouse mouse, long attempt) {
        this.mouse = mouse;
        this.attempt = attempt;
    }

    @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean active) {
        if (!mouse.running || mouse.generation != attempt) return;
        mouse.registering = false;
        mouse.registered = active;
        if (!active) {
            mouse.host = null;
            mouse.selected = null;
            mouse.clearOutput();
            mouse.discoverable = false;
            mouse.bluetoothName.restore();
            mouse.listener.changed("Mouse mode stopped by Android. Press Start to register again.");
        } else {
            boolean named = mouse.bluetoothName.apply();
            mouse.listener.changed(named
                ? "Mouse ready as " + BluetoothName.MOUSE_NAME + ". Make discoverable or connect a paired device."
                : "Mouse ready, but Android rejected the name change. Look for your phone's Bluetooth name.");
        }
    }

    @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
        if (!mouse.running || mouse.generation != attempt) return;
        if (state == BluetoothProfile.STATE_CONNECTED) {
            if (device.getBondState() != BluetoothDevice.BOND_BONDED ||
                (mouse.host != null && !mouse.host.equals(device)) ||
                (!mouse.discoverable && !device.equals(mouse.selected))) {
                mouse.hid.disconnect(device);
                return;
            }
            mouse.host = device;
            mouse.reportSender.reset();
            mouse.selected = device;
            mouse.discoverable = false;
            mouse.clearOutput();
            mouse.boot = false;
            mouse.refreshOutput();
            mouse.listener.changed("Connected to " + mouse.hostName());
        } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
            if (device.equals(mouse.host)) {
                mouse.host = null;
                mouse.clearOutput();
                mouse.boot = false;
                mouse.listener.changed("Disconnected. Choose a paired device to reconnect.");
            } else if (mouse.host == null && device.equals(mouse.selected)) {
                mouse.listener.changed("Connection ended. Select the paired device again.");
            }
        }
    }

    @Override public void onSetProtocol(BluetoothDevice device, byte protocol) {
        if (device.equals(mouse.host)) {
            mouse.boot = protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE;
            mouse.refreshOutput();
        }
    }

    @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
        if (mouse.hid == null || !device.equals(mouse.host)) return;
        if (type != BluetoothHidDevice.REPORT_TYPE_INPUT || id != 0) {
            mouse.hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
            return;
        }
        byte[] report = MouseReport.encode(mouse.buttons.current(), 0, 0, 0, mouse.boot);
        if (bufferSize > 0 && bufferSize < report.length) report = Arrays.copyOf(report, bufferSize);
        mouse.hid.replyReport(device, type, id, report);
    }

    @Override public void onVirtualCableUnplug(BluetoothDevice device) {
        if (device.equals(mouse.host)) {
            mouse.host = null;
            mouse.selected = null;
            mouse.clearOutput();
            mouse.listener.changed("Mouse unplugged by the receiving device.");
        }
    }
}
