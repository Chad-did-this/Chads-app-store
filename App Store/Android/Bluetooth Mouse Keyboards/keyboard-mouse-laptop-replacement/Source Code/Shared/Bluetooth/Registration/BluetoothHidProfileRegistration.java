package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import com.chad.laptopreplacement.reports.MouseHidReportEncoder;
import com.chad.laptopreplacement.device.BluetoothDeviceNameManager;

final class BluetoothHidProfileRegistration {
    static void start(BluetoothMouseAndKeyboardController owner) {
        if (owner.running) { if (owner.hid != null && !owner.registered && !owner.registering) register(owner); return; }
        owner.running = true;
        long attempt = ++owner.generation;
        owner.listener.changed("Starting Bluetooth mouse...");
        try {
            boolean requested = owner.adapter.getProfileProxy(owner.context, new BluetoothProfile.ServiceListener() {
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile != BluetoothProfile.HID_DEVICE) return;
                    BluetoothHidDevice device = (BluetoothHidDevice)proxy;
                    if (!owner.running || owner.generation != attempt) {
                        owner.adapter.closeProfileProxy(profile, proxy);
                        return;
                    }
                    owner.hid = device;
                    register(owner);
                }

                public void onServiceDisconnected(int profile) {
                    if (owner.generation != attempt) return;
                    owner.hid = null;
                    owner.registered = false;
                    owner.registering = false;
                    owner.connectionEnded();
                    owner.host = null;
                    owner.clearOutput();
                    owner.running = false;
                    owner.bluetoothName.restore();
                    owner.listener.changed("Bluetooth profile disconnected. Press Start to retry.");
                }
            }, BluetoothProfile.HID_DEVICE);
            if (!requested) {
                owner.running = false;
                owner.listener.changed("This phone did not provide the Bluetooth HID Device profile.");
            } else {
                owner.handler.postDelayed(() -> {
                    if (owner.running && owner.generation == attempt && !owner.registered) {
                        stop(owner);
                        owner.listener.changed("HID registration timed out. This phone may not support mouse mode. Retry with Bluetooth on.");
                    }
                }, 12000);
            }
        } catch (RuntimeException e) {
            owner.running = false;
            owner.listener.changed("Bluetooth unavailable: " + e.getClass().getSimpleName());
        }
    }





    static void register(BluetoothMouseAndKeyboardController owner) {
        if (owner.hid == null || owner.registering || owner.registered) return;
        owner.registering = true;
        final long attempt = owner.generation;
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            BluetoothDeviceNameManager.MOUSE_NAME, "Motion controlled mouse", "Chad",
            BluetoothHidDevice.SUBCLASS1_COMBO, MouseHidReportEncoder.DESCRIPTOR);
        try {
            boolean requested;
            try {
                requested = owner.hid.registerApp(sdp, null, BluetoothMouseQualityOfServiceSettings.outgoing(), owner.context.getMainExecutor(), new BluetoothHidEventCallbacks(owner, attempt));
                owner.lowLatencyRequested = requested;
            } catch (RuntimeException incompatible) {
                requested = false;
            }
            if (!requested) {
                owner.lowLatencyRequested = false;
                requested = owner.hid.registerApp(sdp, null, null, owner.context.getMainExecutor(), new BluetoothHidEventCallbacks(owner, attempt));
            }
            if (!requested) {
                owner.registering = false;
                owner.listener.changed("Android rejected HID registration. Close other Bluetooth mouse apps and retry.");
            }
        } catch (RuntimeException e) {
            owner.registering = false;
            owner.listener.changed("HID registration failed: " + e.getClass().getSimpleName());
        }
    }





    static void stop(BluetoothMouseAndKeyboardController owner) {
        ++owner.generation;
        owner.connectionEnded();
        owner.running = false;
        owner.lowLatencyRequested = false;
        owner.discoverable = false;
        owner.selected = null;
        try {
            if (owner.hid != null) {
                owner.releaseBeforeDisconnect();
                if (owner.host != null) owner.hid.disconnect(owner.host);
                owner.hid.unregisterApp();
                owner.adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, owner.hid);
            }
        } catch (RuntimeException ignored) {}
        owner.hid = null;
        owner.host = null;
        owner.registered = false;
        owner.registering = false;
        owner.clearOutput();
        owner.bluetoothName.restore();
    }
}
