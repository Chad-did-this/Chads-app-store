package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;

public final class SocksEndpointAddress {

    private static final int IPV4_ADDRESS_TYPE = 1;
    private static final int IPV6_ADDRESS_TYPE = 4;
    private static final int IPV4_ADDRESS_BYTES = 4;
    private static final int IPV6_ADDRESS_BYTES = 16;

    public final InetAddress address;
    public final int port;

    public SocksEndpointAddress(InetAddress address, int port) {
        this.address = address;
        this.port = port;
    }

    public static SocksEndpointAddress read(DataInputStream endpointInput) throws IOException {
        int addressTypeCode = endpointInput.readUnsignedByte();
        int addressByteCount = addressTypeCode == IPV4_ADDRESS_TYPE
            ? IPV4_ADDRESS_BYTES : addressTypeCode == IPV6_ADDRESS_TYPE ? IPV6_ADDRESS_BYTES : 0;
        if (addressByteCount == 0) {
            throw new IOException("Only literal IP destinations supported");
        }
        byte[] ipAddressBytes = new byte[addressByteCount];
        endpointInput.readFully(ipAddressBytes);
        return new SocksEndpointAddress(InetAddress.getByAddress(ipAddressBytes), endpointInput.readUnsignedShort());
    }

    public void write(DataOutputStream endpointOutput) throws IOException {
        byte[] ipAddressBytes = address.getAddress();
        endpointOutput.writeByte(ipAddressBytes.length == IPV4_ADDRESS_BYTES ? IPV4_ADDRESS_TYPE : IPV6_ADDRESS_TYPE);
        endpointOutput.write(ipAddressBytes);
        endpointOutput.writeShort(port);
    }

    public String toString() {
        return address.getHostAddress() + " port " + port;
    }
}
