package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothProfile;
import com.chad.laptopreplacement.device.BluetoothDeviceNameManager;
import com.chad.laptopreplacement.reports.MouseHidReportEncoder;
import java.util.Arrays;

final class BluetoothHidEventCallbacks extends BluetoothHidDevice.Callback {
    private final BluetoothMouseAndKeyboardController owner;
    private final long attempt;

    BluetoothHidEventCallbacks(BluetoothMouseAndKeyboardController owner, long attempt) {
        this.owner=owner;
        this.attempt=attempt;
    }

    @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean active) {
        if (!owner.running || owner.generation != attempt) return;
        owner.registering = false;
        if (!active) owner.connectionEnded();
        owner.registered = active;
        if (!active) {
            owner.host = null;
            owner.selected = null;
            owner.clearOutput();
            owner.discoverable = false;
            owner.bluetoothName.restore();
            owner.listener.changed("Mouse mode stopped by Android. Press Start to register again.");
        } else {
            boolean named = owner.bluetoothName.apply();
            owner.listener.changed(named
                ? "Mouse ready as " + BluetoothDeviceNameManager.MOUSE_NAME + ". Make discoverable or connect a paired device."
                : "Mouse ready, but Android rejected the name change. Look for your phone's Bluetooth name.");
        }
    }

    @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
        if (!owner.running || owner.generation != attempt) return;
        if (state == BluetoothProfile.STATE_CONNECTED) {
            owner.connectionEnded();
            if (device.getBondState() != BluetoothDevice.BOND_BONDED ||
                (owner.host != null && !owner.host.equals(device)) ||
                (!owner.discoverable && !device.equals(owner.selected))) {
                owner.hid.disconnect(device);
                return;
            }
            owner.host = device;
            owner.acceptedReports.set(0);
            owner.failedReports.set(0);
            owner.selected = device;
            owner.discoverable = false;
            owner.clearOutput();
            owner.boot = false;
            owner.refreshOutput();
            owner.listener.changed("Connected to " + owner.hostName());
        } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
            if (device.equals(owner.host) || device.equals(owner.selected)) owner.connectionEnded();
            if (device.equals(owner.host)) {
                owner.host = null;
                owner.clearOutput();
                owner.boot = false;
                owner.listener.changed("Disconnected. Choose a paired device to reconnect.");
            } else if (owner.host == null && device.equals(owner.selected)) {
                owner.listener.changed("Connection ended. Select the paired device again.");
            }
        }
    }

    @Override public void onSetProtocol(BluetoothDevice device, byte protocol) {
        if (owner.running && owner.generation == attempt && device.equals(owner.host)) {
            owner.boot = protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE;
            owner.refreshOutput();
        }
    }

    @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
        if (!owner.running || owner.generation != attempt || owner.hid == null || !device.equals(owner.host)) return;
        if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id == 3 && !owner.boot) {
            owner.hid.replyReport(device,type,id,new byte[]{0});
            return;
        }
        if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id == 2 && !owner.boot) {
            byte[] keys = owner.keyboard.current();
            owner.hid.replyReport(device, type, id, bufferSize > 0 && bufferSize < keys.length ? Arrays.copyOf(keys, bufferSize) : keys);
            return;
        }
        if (type != BluetoothHidDevice.REPORT_TYPE_INPUT || id != (owner.boot ? 0 : 1)) {
            owner.hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
            return;
        }
        byte[] report = MouseHidReportEncoder.encode(owner.buttons.current(), 0, 0, 0, owner.boot);
        if (bufferSize > 0 && bufferSize < report.length) report = Arrays.copyOf(report, bufferSize);
        owner.hid.replyReport(device, type, id, report);
    }

    @Override public void onVirtualCableUnplug(BluetoothDevice device) {
        if (owner.running && owner.generation == attempt && device.equals(owner.host)) {
            owner.connectionEnded();
            owner.host = null;
            owner.selected = null;
            owner.clearOutput();
            owner.listener.changed("Mouse unplugged by the receiving device.");
        }
    }
}
