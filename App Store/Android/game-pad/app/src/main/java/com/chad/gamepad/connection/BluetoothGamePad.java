package com.chad.gamepad.connection;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.chad.gamepad.reports.GameReports;
import com.chad.gamepad.transmission.GameOutput;
import com.chad.gamepad.device.BluetoothName;
import java.util.ArrayList;
import java.util.List;
import com.chad.gamepad.connection.pairing.PairingGuard;

public final class BluetoothGamePad {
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
    private boolean running, registered, registering, discoverable, boot, keyboardOnly;
    private final GameOutput output = new GameOutput();
    private final PairingGuard pairingGuard;
    private long generation;

    public BluetoothGamePad(Context context, BluetoothAdapter adapter, Listener listener) {
        this.context = context;
        this.adapter = adapter;
        this.bluetoothName = new BluetoothName(context, adapter);
        this.listener = listener;
        this.pairingGuard = new PairingGuard(context);
        this.keyboardOnly = pairingGuard.savedKeyboardMode();
    }

    public boolean ready() { return registered; }

    public boolean isKeyboardOnly() { return keyboardOnly; }

    public void setKeyboardOnly(boolean value) {
        if (keyboardOnly == value) return;
        stop();
        keyboardOnly = value;
        pairingGuard.changeMode(value);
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
        if (adapter == null) { listener.changed("No Bluetooth adapter."); return; }
        pairingGuard.begin(adapter.getBondedDevices(),keyboardOnly);
        running = true;
        long attempt = ++generation;
        listener.changed("Starting Game Pad...");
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
                        listener.changed("HID registration timed out. This phone may not support Game Pad mode. Retry with Bluetooth on.");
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
            BluetoothName.DEVICE_NAME, "Keyboard and mouse game controller", "Chad",
            keyboardOnly ? BluetoothHidDevice.SUBCLASS1_KEYBOARD : BluetoothHidDevice.SUBCLASS1_COMBO,
            keyboardOnly ? GameReports.STANDALONE_KEYBOARD_DESCRIPTOR : GameReports.DESCRIPTOR);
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
                        listener.changed("Game Pad mode stopped by Android. Press Start to register again.");
                    } else {
                        boolean named = bluetoothName.apply();
                        listener.changed(named
                            ? "Game Pad ready as " + BluetoothName.DEVICE_NAME + ". Make discoverable or connect a paired device."
                            : "Game Pad ready, but Android rejected the name change. Look for your phone\u0027s Bluetooth name.");
                    }
                }

                @Override public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    if (!running || generation != attempt) return;
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        if (device.getBondState() != BluetoothDevice.BOND_BONDED ||
                            (host != null && !host.equals(device)) ||
                            (!discoverable && !device.equals(selected)) || !pairingGuard.permitted(device)) {
                            hid.disconnect(device);
                            if (!pairingGuard.permitted(device)) listener.changed("Old Bluetooth pairing rejected. Forget this phone on the PC and forget the PC on Android. Then restart Game Pad Bluetooth and pair again.");
                            return;
                        }
                        pairingGuard.accept(device);
                        host = device;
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
                        boolean requestedBoot = protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE;
                        if (boot != requestedBoot) {
                            boot = requestedBoot;
                            refreshOutput();
                        }
                    }
                }

                @Override public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
                    if (hid == null || !device.equals(host)) return;
                    int logicalId=GameReports.logicalId(id & 255,keyboardOnly,boot);
                    if (type != BluetoothHidDevice.REPORT_TYPE_INPUT || logicalId<0) {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
                        return;
                    }
                    byte[] report = output.current(logicalId);
                    if (boot && logicalId == GameReports.MOUSE) report = java.util.Arrays.copyOf(report,3);
                    if (bufferSize > 0 && bufferSize < report.length) report = java.util.Arrays.copyOf(report, bufferSize);
                    hid.replyReport(device, type, id, report);
                }

                @Override public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
                    if (hid == null || !device.equals(host)) return;
                    if (type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && GameReports.logicalId(id & 255,keyboardOnly,boot) == GameReports.KEYBOARD && data != null && data.length == 1) {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS);
                    } else {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_PARAM);
                    }
                }

                @Override public void onVirtualCableUnplug(BluetoothDevice device) {
                    if (device.equals(host)) {
                        host = null;
                        selected = null;
                        clearOutput();
                        listener.changed("Game Pad unplugged by the receiving device.");
                    }
                }
            });
            if (!requested) {
                registering = false;
                listener.changed("Android rejected HID registration. Close other Game Pad apps and retry.");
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
        if (!registered || hid == null) { listener.changed("Start Game Pad mode first."); return; }
        if (host != null) { listener.changed("Disconnect the current device first."); return; }
        if (!pairingGuard.permitted(device)) {
            listener.changed("Remove the old PC pairing on BOTH devices, then restart Game Pad Bluetooth before pairing again.");
            return;
        }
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

    public void state(java.util.Set<Integer> keys,int buttons) {
        if(host!=null) output.state(keys,keyboardOnly?0:buttons);
    }

    public void move(int x,int y,int wheel) {
        if(host!=null && !keyboardOnly) output.move(x,y,boot?0:wheel);
    }

    public void release() {output.release();}

    private void clearOutput() {output.setTarget(null);}

    private void releaseBeforeDisconnect() {output.releaseAndClear();}

    public void close() {stop();output.close();}

    public void setReportRate(int rate) {output.setRate(rate);}

    private void refreshOutput() {
        final BluetoothHidDevice device=hid;
        final BluetoothDevice receiver=host;
        if(!registered||device==null||receiver==null) {
            output.releaseAndClear();
            return;
        }
        final boolean bootMode=boot, keysOnly=keyboardOnly;
        output.setTarget((id,report)->{
            int wireId=GameReports.wireId(id,keysOnly,bootMode);
            if(wireId<0) return true;
            return device.sendReport(receiver,wireId,
                bootMode&&id==GameReports.MOUSE?java.util.Arrays.copyOf(report,3):report);
        });
    }
}
