package com.chad.usbterminal.usb;

import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;

public final class SerialSession implements AutoCloseable {
    public interface Listener {
        void connected();
        void received(byte[] bytes);
        void ended(String reason);
    }

    private final UsbManager manager;
    private final UsbDevice device;
    private final int baud;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayBlockingQueue<byte[]> writes = new ArrayBlockingQueue<>(64);
    private volatile boolean stopped;
    private Thread worker;

    public SerialSession(UsbManager manager, UsbDevice device, int baud, Listener listener) {
        this.manager = manager;
        this.device = device;
        this.baud = baud;
        this.listener = listener;
    }

    public void start() {
        if (worker != null) throw new IllegalStateException("Already started");
        worker = new Thread(this::run, "usb-serial");
        worker.start();
    }

    public boolean send(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        return !stopped && data.length <= 8192 && writes.offer(data);
    }

    private void run() {
        String reason = "Disconnected";
        try (CdcPort port = CdcPort.open(manager, device, baud)) {
            if (stopped) return;
            main.post(() -> { if (!stopped) listener.connected(); });
            byte[] buffer = new byte[4096];
            while (!stopped) {
                if (!manager.getDeviceList().containsKey(device.getDeviceName()))
                    throw new IOException("USB device unplugged");
                byte[] next = writes.poll();
                if (next != null) port.write(next);
                int count = port.read(buffer);
                if (count > 0) {
                    byte[] data = Arrays.copyOf(buffer, count);
                    main.post(() -> { if (!stopped) listener.received(data); });
                }
            }
        } catch (IOException | RuntimeException error) {
            reason = error.getMessage() == null ? "USB connection failed" : error.getMessage();
        } finally {
            stopped = true;
            writes.clear();
            String message = reason;
            main.post(() -> listener.ended(message));
        }
    }

    @Override public void close() {
        stopped = true;
        writes.clear();
    }
}
