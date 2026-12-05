package com.chad.gyromouse.connection;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.chad.gyromouse.reports.MouseReport;
import com.chad.gyromouse.transmission.MouseOutput;
import com.chad.gyromouse.buttons.MouseButtons;
import com.chad.gyromouse.device.BluetoothName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;

public final class BluetoothMouse {
    public interface Listener {
        void changed(String status);
    }

    private final Context context;
    private final BluetoothAdapter adapter;
    private final BluetoothName bluetoothName;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private BluetoothDevice selected;
    private boolean running, registered, registering, discoverable, boot;
    private final KeyboardOutput keyboard = new KeyboardOutput();
    private final MouseOutput output = new MouseOutput();
    private final MouseButtons buttons = new MouseButtons(output);
    private long generation;
    private final AtomicLong acceptedReports = new AtomicLong();
    private final AtomicLong failedReports = new AtomicLong();





    public BluetoothMouse(Context context, BluetoothAdapter adapter, Listener listener) {
        this.context = context;
        this.adapter = adapter;
        this.bluetoothName = new BluetoothName(context, adapter);
        this.listener = listener;
    }





    public boolean ready() { return registered; }
    public String connectedAddress() {
        return host == null ? null : host.getAddress();
    }





    public boolean connected() { return host != null; }
    public void allowPairing(boolean allow) { discoverable = allow; }





    public String hostName() {
        if (host == null) return "";
        try {
            String name = host.getName();
            return name == null ? host.getAddress() : name;
        } catch (SecurityException e) { return "paired device"; }
    }





    public void start() {
        if (running) { if (hid != null && !registered && !registering) register(); return; }
        running = true;
        long attempt = ++generation;
        listener.changed("Starting Bluetooth mouse...");
        try {
            boolean requested = adapter.getProfileProxy(context, new BluetoothProfile.ServiceListener() {
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile != BluetoothProfile.HID_DEVICE) return;
                    BluetoothHidDevice device = (BluetoothHidDevice)proxy;
                    if (!running || generation != attempt) {
                        adapter.closeProfileProxy(profile, proxy);
                        return;
                    }
                    hid = device;
                    register();
                }

                public void onServiceDisconnected(int profile) {
                    if (generation != attempt) return;
                    hid = null;
                    registered = false;
                    registering = false;
                    host = null;
                    clearOutput();
                    running = false;
                    bluetoothName.restore();
                    listener.changed("Bluetooth profile disconnected. Press Start to retry.");
                }
            }, BluetoothProfile.HID_DEVICE);
            if (!requested) {
                running = false;
                listener.changed("This phone did not provide the Bluetooth HID Device profile.");
            } else {
                handler.postDelayed(() -> {
                    if (running && generation == attempt && !registered) {
                        stop();
                        listener.changed("HID registration timed out. This phone may not support mouse mode. Retry with Bluetooth on.");
                    }
                }, 12000);
            }
        } catch (RuntimeException e) {
            running = false;
            listener.changed("Bluetooth unavailable: " + e.getClass().getSimpleName());
        }
    }





    private void register() {
        if (hid == null || registering || registered) return;
        registering = true;
        final long attempt = generation;
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            BluetoothName.MOUSE_NAME, "Motion controlled mouse", "Chad",
            BluetoothHidDevice.SUBCLASS1_COMBO, MouseReport.DESCRIPTOR);
        try {
            boolean requested = hid.registerApp(sdp, null, null, context.getMainExecutor(), new BluetoothHidDevice.Callback() {
                @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean active) {
                    if (!running || generation != attempt) return;
                    registering = false;
                    registered = active;
                    if (!active) {
                        host = null;
                        selected = null;
                        clearOutput();
                        discoverable = false;
                        bluetoothName.restore();
                        listener.changed("Mouse mode stopped by Android. Press Start to register again.");
                    } else {
                        boolean named = bluetoothName.apply();
                        listener.changed(named
                            ? "Mouse ready as " + BluetoothName.MOUSE_NAME + ". Make discoverable or connect a paired device."
                            : "Mouse ready, but Android rejected the name change. Look for your phone's Bluetooth name.");
                    }
                }

                @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    if (!running || generation != attempt) return;
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        if (device.getBondState() != BluetoothDevice.BOND_BONDED ||
                            (host != null && !host.equals(device)) ||
                            (!discoverable && !device.equals(selected))) {
                            hid.disconnect(device);
                            return;
                        }
                        host = device;
                        acceptedReports.set(0);
                        failedReports.set(0);
                        selected = device;
                        discoverable = false;
                        clearOutput();
                        boot = false;
                        refreshOutput();
                        listener.changed("Connected to " + hostName());
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        if (device.equals(host)) {
                            host = null;
                            clearOutput();
                            boot = false;
                            listener.changed("Disconnected. Choose a paired device to reconnect.");
                        } else if (host == null && device.equals(selected)) {
                            listener.changed("Connection ended. Select the paired device again.");
                        }
                    }
                }

                @Override public void onSetProtocol(BluetoothDevice device, byte protocol) {
                    if (device.equals(host)) {
                        boot = protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE;
                        refreshOutput();
                    }
                }

                @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
                    if (hid == null || !device.equals(host)) return;
                    if (type == BluetoothHidDevice.REPORT_TYPE_INPUT && id == 2 && !boot) {
                        byte[] keys = keyboard.current();
                        hid.replyReport(device, type, id, bufferSize > 0 && bufferSize < keys.length ? Arrays.copyOf(keys, bufferSize) : keys);
                        return;
                    }
                    if (type != BluetoothHidDevice.REPORT_TYPE_INPUT || id != (boot ? 0 : 1)) {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
                        return;
                    }
                    byte[] report = MouseReport.encode(buttons.current(), 0, 0, 0, boot);
                    if (bufferSize > 0 && bufferSize < report.length) report = Arrays.copyOf(report, bufferSize);
                    hid.replyReport(device, type, id, report);
                }

                @Override public void onVirtualCableUnplug(BluetoothDevice device) {
                    if (device.equals(host)) {
                        host = null;
                        selected = null;
                        clearOutput();
                        listener.changed("Mouse unplugged by the receiving device.");
                    }
                }
            });
            if (!requested) {
                registering = false;
                listener.changed("Android rejected HID registration. Close other Bluetooth mouse apps and retry.");
            }
        } catch (RuntimeException e) {
            registering = false;
            listener.changed("HID registration failed: " + e.getClass().getSimpleName());
        }
    }





    public List<BluetoothDevice> paired() {
        return new ArrayList<>(adapter.getBondedDevices());
    }





    public void connect(BluetoothDevice device) {
        if (!registered || hid == null) { listener.changed("Start mouse mode first."); return; }
        if (host != null) { listener.changed("Disconnect the current device first."); return; }
        selected = device;
        discoverable = false;
        if (hid.connect(device)) listener.changed("Connecting... Accept any prompt on the receiving device.");
        else listener.changed("Connection could not start. Pair from the receiving device first.");
    }





    public void disconnect() {
        discoverable = false;
        selected = null;
        if (host != null && hid != null) {
            releaseBeforeDisconnect();
            hid.disconnect(host);
        } else listener.changed("No connected device.");
    }





    public void stop() {
        ++generation;
        running = false;
        discoverable = false;
        selected = null;
        try {
            if (hid != null) {
                releaseBeforeDisconnect();
                if (host != null) hid.disconnect(host);
                hid.unregisterApp();
                adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
            }
        } catch (RuntimeException ignored) {}
        hid = null;
        host = null;
        registered = false;
        registering = false;
        clearOutput();
        bluetoothName.restore();
    }





    public void setButton(int mask, boolean pressed) {
        if (host != null) buttons.setPressed(mask, pressed);
    }





    public void release() {
        buttons.release();
        keyboard.cancel();
    }





    private void clearOutput() {
        keyboard.setTarget(null);
        buttons.clear();
        output.setTarget(null);
    }





    private void releaseBeforeDisconnect() {
        keyboard.cancel();
        keyboard.setTarget(null);
        buttons.clear();
        output.releaseAndClear();
    }





    public void close() {
        stop();
        output.close();
    }





    public void setReportRate(int rate) {
        output.setReportRate(rate);
    }





    public void discardMotion() {
        output.discardMotion();
    }





    public void move(int x, int y) {
        if (x != 0 || y != 0) output.enqueue(buttons.current(),x,y,0,false);
    }





    public void setGestureButton(int mask, boolean pressed) {
        if (host != null) buttons.setGesture(mask, pressed);
    }




    public boolean typeText(String text) { return keyboard.type(text); }




    public boolean shortcut(int modifiers, int... keys) { return keyboard.shortcut(modifiers, keys); }




    public void scroll(int ticks) {
        if (!boot && ticks != 0) output.enqueue(buttons.current(),0,0,ticks,false);
    }





    public String reportStatus() {
        return acceptedReports.get() + " movement reports accepted | " + failedReports.get() + " rejected";
    }





    private void refreshOutput() {
        final BluetoothHidDevice device = hid;
        final BluetoothDevice receiver = host;
        final boolean bootMode = boot;
        keyboard.setTarget(!bootMode && registered && device != null && receiver != null
                ? bytes -> device.sendReport(receiver, 2, bytes) : null);
        if (!registered || device == null || receiver == null) {
            output.setTarget(null);
            return;
        }
        output.setTarget((mask,x,y,wheel) -> {
            boolean sent = false;
            try {
                sent = device.sendReport(receiver,bootMode ? 0 : 1,MouseReport.encode(mask,x,y,wheel,bootMode));
            } catch (RuntimeException ignored) {}
            if (x != 0 || y != 0) {
                if (sent) acceptedReports.incrementAndGet();
                else failedReports.incrementAndGet();
            }
            return sent;
        });
        output.enqueue(buttons.current(),0,0,0,true);
    }
}
