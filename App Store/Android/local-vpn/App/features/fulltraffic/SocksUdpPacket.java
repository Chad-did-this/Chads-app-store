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

    public static final int MAXIMUM_SOCKS_UDP_FRAME_BYTES = 65507;
    public final SocksEndpointAddress destinationEndpoint;
    public final byte[] udpPayloadBytes;

    private SocksUdpPacket(SocksEndpointAddress destinationEndpoint, byte[] udpPayloadBytes) {

        this.destinationEndpoint = destinationEndpoint;
        this.udpPayloadBytes = udpPayloadBytes;
    }

    public static SocksUdpPacket decodeSocksUdpFrame(byte[] encodedUdpFrame, int frameByteCount) throws IOException {

        if (!hasValidSocksUdpFrameSize(encodedUdpFrame, frameByteCount)) {
            throw new IOException("Invalid SOCKS UDP frame size");
        }
        DataInputStream frameInput = new DataInputStream(new ByteArrayInputStream(encodedUdpFrame, 0, frameByteCount));
        if (frameInput.readUnsignedShort() != EXPECTED_RESERVED_VALUE) {
            throw new IOException("Invalid SOCKS UDP reserved bytes");
        }
        if (frameInput.readUnsignedByte() != UNFRAGMENTED_PACKET_VALUE) {
            throw new IOException("SOCKS UDP fragmentation unsupported");
        }
        SocksEndpointAddress destinationEndpoint = SocksEndpointAddress.readSocksEndpointAddress(frameInput);
        byte[] udpPayloadBytes = new byte[frameInput.available()];
        frameInput.readFully(udpPayloadBytes);
        return new SocksUdpPacket(destinationEndpoint, udpPayloadBytes);
    }

    private static boolean hasValidSocksUdpFrameSize(byte[] encodedUdpFrame, int frameByteCount) {

        return encodedUdpFrame != null
            && frameByteCount >= MINIMUM_FRAME_BYTES
            && frameByteCount <= encodedUdpFrame.length
            && frameByteCount <= MAXIMUM_SOCKS_UDP_FRAME_BYTES;
    }

    public static boolean canEncodePayloadWithinUdpSizeLimit(SocksEndpointAddress destinationEndpoint, int payloadLength) {

        int headerByteCount = FIXED_FRAME_OVERHEAD_BYTES + destinationEndpoint.endpointIpAddress.getAddress().length;
        return payloadLength >= 0 && payloadLength <= MAXIMUM_SOCKS_UDP_FRAME_BYTES - headerByteCount;
    }

    public static byte[] encodeSocksUdpFrame(SocksEndpointAddress destinationEndpoint, byte[] udpPayloadBytes) throws IOException {

        if (!canEncodePayloadWithinUdpSizeLimit(destinationEndpoint, udpPayloadBytes.length)) {
            throw new IOException("SOCKS UDP reply too large");
        }
        ByteArrayOutputStream encodedFrameBuffer = new ByteArrayOutputStream();
        DataOutputStream frameOutput = new DataOutputStream(encodedFrameBuffer);
        frameOutput.writeShort(EXPECTED_RESERVED_VALUE);
        frameOutput.writeByte(UNFRAGMENTED_PACKET_VALUE);
        destinationEndpoint.writeSocksEndpointAddress(frameOutput);
        frameOutput.write(udpPayloadBytes);
        return encodedFrameBuffer.toByteArray();
    }
}
