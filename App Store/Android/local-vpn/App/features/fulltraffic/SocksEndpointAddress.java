package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;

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
        int addressByteCount = getAddressByteCountForType(addressTypeCode);
        byte[] ipAddressBytes = new byte[addressByteCount];
        endpointInput.readFully(ipAddressBytes);
        return new SocksEndpointAddress(InetAddress.getByAddress(ipAddressBytes), endpointInput.readUnsignedShort());
    }

    private static int getAddressByteCountForType(int addressTypeCode) throws IOException {

        if (addressTypeCode == IPV4_ADDRESS_TYPE) {
            return IPV4_ADDRESS_BYTES;
        }

        if (addressTypeCode == IPV6_ADDRESS_TYPE) {
            return IPV6_ADDRESS_BYTES;
        }

        throw new IOException("Only literal IP destinations supported");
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
