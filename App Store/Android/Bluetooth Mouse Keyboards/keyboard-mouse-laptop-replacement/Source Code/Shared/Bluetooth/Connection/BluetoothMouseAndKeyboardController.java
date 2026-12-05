package com.chad.laptopreplacement.connection;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.chad.laptopreplacement.transmission.MouseReportTransmissionController;
import com.chad.laptopreplacement.transmission.InputSamplingStatistics;
import com.chad.laptopreplacement.buttons.MouseButtonStateController;
import com.chad.laptopreplacement.device.BluetoothDeviceNameManager;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;

public final class BluetoothMouseAndKeyboardController {
    public interface Listener {
        void changed(String status);
    }

    final Context context;
    final BluetoothAdapter adapter;
    final BluetoothDeviceNameManager bluetoothName;
    final Listener listener;
    final Handler handler = new Handler(Looper.getMainLooper());
    BluetoothHidDevice hid;
    volatile BluetoothDevice host;
    BluetoothDevice selected;
    boolean running, registered, registering, discoverable, boot;
    final BluetoothHidReportTransport transport = new BluetoothHidReportTransport();
    final KeyboardReportTransmissionQueue keyboard = new KeyboardReportTransmissionQueue();
    final MouseReportTransmissionController output = new MouseReportTransmissionController();
    final InputSamplingStatistics inputStats = new InputSamplingStatistics();
    final MouseButtonStateController buttons = new MouseButtonStateController(output);
    volatile long generation;
    final AtomicLong acceptedReports = new AtomicLong();
    final AtomicLong failedReports = new AtomicLong();

    public BluetoothMouseAndKeyboardController(Context context, BluetoothAdapter adapter, Listener listener) {
        this.context = context;
        this.adapter = adapter;
        this.bluetoothName = new BluetoothDeviceNameManager(context, adapter);
        this.listener = listener;
        output.onRepeatedFailure(() -> {
            long attempt=generation;
            BluetoothDevice receiver=host;
            handler.post(() -> recoverFailedTransport(attempt,receiver));
        });
    }

    public boolean ready() { return registered; }

    public boolean connecting() { return connecting; }
    boolean connecting;
    long connectionAttempt;
    boolean recovering;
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

    public void start() { BluetoothHidProfileRegistration.start(this); }

    boolean lowLatencyRequested;



    public List<BluetoothDevice> paired() {
        return new ArrayList<>(adapter.getBondedDevices());
    }

    public void connect(BluetoothDevice device) { BluetoothPairedDeviceConnection.connect(this,device); }

    void connectionEnded() { connecting = false; recovering = false; connectionAttempt++; }

    private void recoverFailedTransport(long attempt,BluetoothDevice receiver) { BluetoothFailedReportRecovery.recoverFailedTransport(this,attempt,receiver); }

    public void disconnect() { BluetoothPairedDeviceConnection.disconnect(this); }

    public void stop() { BluetoothHidProfileRegistration.stop(this); }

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

    void clearOutput() { BluetoothHidReportRouting.clearOutput(this); }

    void releaseBeforeDisconnect() { BluetoothHidReportRouting.releaseBeforeDisconnect(this); }

    public void close() {
        handler.removeCallbacksAndMessages(null);
        stop();
        keyboard.close();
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

    public void noteTouchDispatch(long timestamp,long processing,int samples,long oldestAgeMs,long newestAgeMs) {
        inputStats.recordTouch(timestamp,processing,samples,oldestAgeMs,newestAgeMs);
    }

    private final BluetoothKeyboardZoomShortcutRateLimiter zoomShortcut = new BluetoothKeyboardZoomShortcutRateLimiter();

    public void zoomStep(boolean zoomIn) { zoomShortcut.send(keyboard,zoomIn); }

    public void noteInput(String source,long timestamp,long processing) { BluetoothInputPerformanceReporting.noteInput(this,source,timestamp,processing); }

    public void resetPerformance() { BluetoothInputPerformanceReporting.resetPerformance(this); }

    public String performanceStatus() { return BluetoothInputPerformanceReporting.performanceStatus(this); }

    public String reportStatus() { return BluetoothInputPerformanceReporting.reportStatus(this); }

    void refreshOutput() { BluetoothHidReportRouting.refreshOutput(this); }
}
