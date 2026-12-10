package com.chads.localvpn.forward;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class SocksUdpPacket {

    private static final int MINIMUM_FRAME_BYTES = 4;
    private static final int FIXED_FRAME_OVERHEAD_BYTES = 6;
    private static final int EXPECTED_RESERVED_VALUE = 0;
    private static final int UNFRAGMENTED_PACKET_VALUE = 0;

    public static final int MAX_FRAME = 65507;
    public final SocksEndpointAddress destination;
    public final byte[] payload;

    private SocksUdpPacket(SocksEndpointAddress destination, byte[] payload) {
        this.destination = destination;
        this.payload = payload;
    }

    public static SocksUdpPacket decode(byte[] encodedUdpFrame, int frameByteCount) throws IOException {
        if (encodedUdpFrame == null || frameByteCount < MINIMUM_FRAME_BYTES || frameByteCount > encodedUdpFrame.length || frameByteCount > MAX_FRAME) {
            throw new IOException("Invalid SOCKS UDP frame size");
        }
        DataInputStream frameInput = new DataInputStream(new ByteArrayInputStream(encodedUdpFrame, 0, frameByteCount));
        if (frameInput.readUnsignedShort() != EXPECTED_RESERVED_VALUE) {
            throw new IOException("Invalid SOCKS UDP reserved bytes");
        }
        if (frameInput.readUnsignedByte() != UNFRAGMENTED_PACKET_VALUE) {
            throw new IOException("SOCKS UDP fragmentation unsupported");
        }
        SocksEndpointAddress destination = SocksEndpointAddress.read(frameInput);
        byte[] payload = new byte[frameInput.available()];
        frameInput.readFully(payload);
        return new SocksUdpPacket(destination, payload);
    }

    public static boolean fits(SocksEndpointAddress destination, int payloadLength) {
        int headerByteCount = FIXED_FRAME_OVERHEAD_BYTES + destination.address.getAddress().length;
        return payloadLength >= 0 && payloadLength <= MAX_FRAME - headerByteCount;
    }

    public static byte[] encode(SocksEndpointAddress destination, byte[] payload) throws IOException {
        if (!fits(destination, payload.length)) {
            throw new IOException("SOCKS UDP reply too large");
        }
        ByteArrayOutputStream encodedFrameBuffer = new ByteArrayOutputStream();
        DataOutputStream frameOutput = new DataOutputStream(encodedFrameBuffer);
        frameOutput.writeShort(EXPECTED_RESERVED_VALUE);
        frameOutput.writeByte(UNFRAGMENTED_PACKET_VALUE);
        destination.write(frameOutput);
        frameOutput.write(payload);
        return encodedFrameBuffer.toByteArray();
    }
}
