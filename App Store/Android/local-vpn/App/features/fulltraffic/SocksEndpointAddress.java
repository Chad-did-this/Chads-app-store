package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;

public final class SocksEndpointAddress {

    private static final int IPV4_ADDRESS_TYPE = 1;
    private static final int IPV6_ADDRESS_TYPE = 4;
    private static final int IPV4_ADDRESS_BYTES = 4;
    private static final int IPV6_ADDRESS_BYTES = 16;

    public final InetAddress endpointIpAddress;
    public final int endpointPortNumber;

    public SocksEndpointAddress(InetAddress endpointIpAddress, int endpointPortNumber) {
        this.endpointIpAddress = endpointIpAddress;
        this.endpointPortNumber = endpointPortNumber;
    }

    public static SocksEndpointAddress readSocksEndpointAddress(DataInputStream endpointInput) throws IOException {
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

    public void writeSocksEndpointAddress(DataOutputStream endpointOutput) throws IOException {
        byte[] ipAddressBytes = endpointIpAddress.getAddress();
        endpointOutput.writeByte(ipAddressBytes.length == IPV4_ADDRESS_BYTES ? IPV4_ADDRESS_TYPE : IPV6_ADDRESS_TYPE);
        endpointOutput.write(ipAddressBytes);
        endpointOutput.writeShort(endpointPortNumber);
    }

    public String toString() {
        return endpointIpAddress.getHostAddress() + " port " + endpointPortNumber;
    }
}
