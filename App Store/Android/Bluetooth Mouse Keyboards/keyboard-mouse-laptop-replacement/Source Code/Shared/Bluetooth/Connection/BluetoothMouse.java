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
import com.chad.gyromouse.transmission.InputStatistics;
import com.chad.gyromouse.buttons.MouseButtons;
import com.chad.gyromouse.device.BluetoothName;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;

public final class BluetoothMouse {
    public interface Listener {
        void changed(String status);
    }

    private final Context context;
    private final BluetoothAdapter adapter;
    final BluetoothName bluetoothName;
    final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    BluetoothHidDevice hid;
    volatile BluetoothDevice host;
    BluetoothDevice selected;
    boolean running, registered, registering, discoverable, boot;
    private final HidTransport transport = new HidTransport();
    final KeyboardOutput keyboard = new KeyboardOutput();
    private final MouseOutput output = new MouseOutput();
    private final InputStatistics inputStats = new InputStatistics();
    final MouseButtons buttons = new MouseButtons(output);
    volatile long generation;
    final AtomicLong acceptedReports = new AtomicLong();
    final AtomicLong failedReports = new AtomicLong();





    public BluetoothMouse(Context context, BluetoothAdapter adapter, Listener listener) {
        this.context = context;
        this.adapter = adapter;
        this.bluetoothName = new BluetoothName(context, adapter);
        this.listener = listener;
        output.onRepeatedFailure(() -> {
            long attempt=generation;
            BluetoothDevice receiver=host;
            handler.post(() -> recoverFailedTransport(attempt,receiver));
        });
    }





    public boolean ready() { return registered; }

    public boolean connecting() { return connecting; }
    private boolean connecting;
    private long connectionAttempt;
    private boolean recovering;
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
                    connectionEnded();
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





    private boolean lowLatencyRequested;

    private void register() {
        if (hid == null || registering || registered) return;
        registering = true;
        final long attempt = generation;
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            BluetoothName.MOUSE_NAME, "Motion controlled mouse", "Chad",
            BluetoothHidDevice.SUBCLASS1_COMBO, MouseReport.DESCRIPTOR);
        try {
            boolean requested;
            try {
                requested = hid.registerApp(sdp, null, MouseQualityOfService.outgoing(), context.getMainExecutor(), new HidCallbacks(this, attempt));
                lowLatencyRequested = requested;
            } catch (RuntimeException incompatible) {
                requested = false;
            }
            if (!requested) {
                lowLatencyRequested = false;
                requested = hid.registerApp(sdp, null, null, context.getMainExecutor(), new HidCallbacks(this, attempt));
            }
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
        if (connecting) return;
        selected = device;
        discoverable = false;
        try { connecting = hid.connect(device); }
        catch (RuntimeException failure) { connecting=false; }
        if (connecting) listener.changed("Connecting... Accept any prompt on the receiving device.");
        else listener.changed("Connection could not start. Pair from the receiving device first.");
        if (connecting) {
            long attempt = ++connectionAttempt;
            handler.postDelayed(() -> {
                if (connectionAttempt == attempt && connecting && host == null) {
                    connecting = false;
                    try { if(hid!=null) hid.disconnect(device); } catch(RuntimeException ignored) {}
                    listener.changed("Connection timed out. Choose a paired device to retry.");
                }
            }, 15000);
        }
    }





    void connectionEnded() { connecting = false; recovering = false; connectionAttempt++; }


    private void recoverFailedTransport(long attempt, BluetoothDevice receiver) {
        if (generation!=attempt || receiver==null || !receiver.equals(host) || !registered || hid==null || recovering) return;
        recovering=true;
        releaseBeforeDisconnect();
        boolean disconnected=false;
        try { disconnected=hid.disconnect(receiver); } catch(RuntimeException ignored) {}
        if (!disconnected) {
            stop();
            listener.changed("Bluetooth transport failed. Reconnecting to the saved computer.");
            return;
        }
        listener.changed("Bluetooth reports repeatedly rejected; reconnecting...");
        handler.postDelayed(() -> {
            if(generation==attempt && recovering && receiver.equals(host)) {
                stop();
                listener.changed("Bluetooth transport recovery timed out. Reconnecting.");
            }
        },3000);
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
        connectionEnded();
        running = false;
        lowLatencyRequested = false;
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





    public void releaseMouse() {
        buttons.release();
    }



    public void cancelKeyboard() { keyboard.cancel(); }



    public void release() {
        buttons.release();
        keyboard.cancel();
    }





    void clearOutput() {
        keyboard.setTarget(null);
        buttons.clear();
        output.setTarget(null);
    }





    private void releaseBeforeDisconnect() {
        keyboard.setTarget(null);
        buttons.clear();
        output.releaseAndClear();
    }





    public void close() {
        handler.removeCallbacksAndMessages(null);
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
        if (host != null) buttons.move(x,y);
    }





    public void setGestureButton(int mask, boolean pressed) {
        if (host != null) buttons.setGesture(mask, pressed);
    }




    public boolean typeText(String text) { return keyboard.type(text); }




    public boolean shortcut(int modifiers, int... keys) { return keyboard.shortcut(modifiers, keys); }




    public void horizontalScroll(int ticks) {
        if (host != null && registered && !boot && !recovering && ticks != 0) buttons.pan(ticks);
    }



    public void scroll(int ticks) {
        if (host != null && !boot) buttons.scroll(ticks);
    }





    public void noteTouchDispatch(long timestamp,long processing,int samples,long ageMs) {
        inputStats.recordTouch(timestamp,processing,samples,ageMs);
    }



    private long lastZoom;
    public void zoomStep(boolean in) {
        long now=android.os.SystemClock.uptimeMillis();
        if(now-lastZoom<70) return;
        lastZoom=now;
        keyboard.shortcut(1,in?46:45);
    }



    public void noteInput(String source,long timestamp,long processing) {
        inputStats.record(source,timestamp,processing);
    }



    public void resetPerformance() {
        inputStats.reset();
        output.resetStatistics();
    }



    public String performanceStatus() {
        return "Keyboard failed batches: " + keyboard.failedBatches() + "\n" + (lowLatencyRequested ? "Low-latency QoS requested (not verified)" : "Default Bluetooth QoS") + "\n" + inputStats.summary() + "\n" + output.statistics();
    }



    public String reportStatus() {
        return acceptedReports.get() + " movement reports accepted | " + failedReports.get() + " rejected";
    }





    void refreshOutput() {
        final BluetoothHidDevice device = hid;
        final BluetoothDevice receiver = host;
        final boolean bootMode = boot;
        keyboard.setTarget(!bootMode && registered && device != null && receiver != null
                ? bytes -> transport.send(device, receiver, 2, bytes) : null);
        if (!registered || device == null || receiver == null) {
            output.setTarget(null);
            return;
        }
        output.setTarget(new MouseOutput.Target() {
            public boolean send(int mask,int x,int y,int wheel) {
                boolean sent=transport.send(device,receiver,bootMode?0:1,MouseReport.encode(mask,x,y,wheel,bootMode));
                if(x!=0 || y!=0) {
                    if(sent) acceptedReports.incrementAndGet();
                    else failedReports.incrementAndGet();
                }
                return sent;
            }

            public boolean sendPan(int ticks) {
                return !bootMode && transport.send(device,receiver,3,MouseReport.encodePan(ticks));
            }
        });
        output.enqueue(buttons.current(),0,0,0,true);
    }
}
