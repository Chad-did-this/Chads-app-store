package com.chad.usbterminal.usb;

import android.hardware.usb.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class CdcPort implements AutoCloseable {
    private final UsbDeviceConnection connection;
    private final UsbInterface control, data;
    private final UsbEndpoint input, output;
    private volatile boolean closed;

    private CdcPort(UsbDeviceConnection connection, UsbInterface control,
                    UsbInterface data, UsbEndpoint input, UsbEndpoint output) {
        this.connection = connection;
        this.control = control;
        this.data = data;
        this.input = input;
        this.output = output;
    }

    private static UsbInterface[] interfaces(UsbDevice device) {
        UsbInterface control = null, data = null;
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface item = device.getInterface(i);
            if (item.getInterfaceClass() == UsbConstants.USB_CLASS_COMM
                    && item.getInterfaceSubclass() == 2) {
                if (control != null) return null;
                control = item;
            }
            if (item.getInterfaceClass() == UsbConstants.USB_CLASS_CDC_DATA) {
                if (data != null) return null;
                data = item;
            }
        }
        if (control == null || data == null) return null;
        return new UsbInterface[]{control, data};
    }

    private static UsbEndpoint endpoint(UsbInterface data, int direction) {
        for (int i = 0; i < data.getEndpointCount(); i++) {
            UsbEndpoint ep = data.getEndpoint(i);
            if (ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK
                    && ep.getDirection() == direction) return ep;
        }
        return null;
    }

    public static boolean supports(UsbDevice device) {
        UsbInterface[] pair = interfaces(device);
        return pair != null && endpoint(pair[1], UsbConstants.USB_DIR_IN) != null
                && endpoint(pair[1], UsbConstants.USB_DIR_OUT) != null;
    }

    public static CdcPort open(UsbManager manager, UsbDevice device, int baud) throws IOException {
        UsbInterface[] pair = interfaces(device);
        if (pair == null || !supports(device)) throw new IOException("Unsupported USB serial interface");
        UsbDeviceConnection connection = manager.openDevice(device);
        if (connection == null) throw new IOException("USB permission or connection failed");
        CdcPort port = new CdcPort(connection, pair[0], pair[1],
                endpoint(pair[1], UsbConstants.USB_DIR_IN),
                endpoint(pair[1], UsbConstants.USB_DIR_OUT));
        try {
            if (!connection.claimInterface(pair[0], true) || !connection.claimInterface(pair[1], true))
                throw new IOException("Could not claim USB interfaces");
            byte[] coding = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(baud).put((byte) 0).put((byte) 0).put((byte) 8).array();
            if (connection.controlTransfer(0x21, 0x20, 0, pair[0].getId(),
                    coding, coding.length, 1000) != coding.length)
                throw new IOException("Serial configuration rejected");
            if (connection.controlTransfer(0x21, 0x22, 1, pair[0].getId(),
                    null, 0, 1000) < 0)
                throw new IOException("Serial control request rejected");
            return port;
        } catch (IOException | RuntimeException error) {
            port.close();
            throw error;
        }
    }

    public int read(byte[] buffer) {
        if (closed) return -1;
        return connection.bulkTransfer(input, buffer, buffer.length, 200);
    }

    public void write(byte[] bytes) throws IOException {
        int offset = 0;
        while (offset < bytes.length) {
            if (closed) throw new IOException("Disconnected");
            int sent = connection.bulkTransfer(output, bytes, offset,
                    Math.min(4096, bytes.length - offset), 1000);
            if (sent <= 0) throw new IOException("USB write failed");
            offset += sent;
        }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            connection.releaseInterface(data);
            connection.releaseInterface(control);
        } finally {
            connection.close();
        }
    }
}
