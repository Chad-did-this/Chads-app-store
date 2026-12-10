package com.chads.localvpn.forward;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class SocksUdpPacket {
    public static final int MAX_FRAME = 65507;
    public final SocksEndpointAddress destination;
    public final byte[] payload;

    private SocksUdpPacket(SocksEndpointAddress destination, byte[] payload) {
        this.destination = destination;
        this.payload = payload;
    }

    public static SocksUdpPacket decode(byte[] frame, int length) throws IOException {
        if (frame == null || length < 4 || length > frame.length || length > MAX_FRAME) {
            throw new IOException("Invalid SOCKS UDP frame size");
        }
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(frame, 0, length));
        if (input.readUnsignedShort() != 0) {
            throw new IOException("Invalid SOCKS UDP reserved bytes");
        }
        if (input.readUnsignedByte() != 0) {
            throw new IOException("SOCKS UDP fragmentation unsupported");
        }
        SocksEndpointAddress destination = SocksEndpointAddress.read(input);
        byte[] payload = new byte[input.available()];
        input.readFully(payload);
        return new SocksUdpPacket(destination, payload);
    }

    public static boolean fits(SocksEndpointAddress destination, int payloadLength) {
        int overhead = 6 + destination.address.getAddress().length;
        return payloadLength >= 0 && payloadLength <= MAX_FRAME - overhead;
    }

    public static byte[] encode(SocksEndpointAddress destination, byte[] payload) throws IOException {
        if (!fits(destination, payload.length)) {
            throw new IOException("SOCKS UDP reply too large");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.writeShort(0);
        output.writeByte(0);
        destination.write(output);
        output.write(payload);
        return bytes.toByteArray();
    }
}
