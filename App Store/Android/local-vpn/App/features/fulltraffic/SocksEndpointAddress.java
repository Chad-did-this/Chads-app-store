package com.chads.localvpn.forward;

import java.io.*;
import java.net.*;

public final class SocksEndpointAddress {
    public final InetAddress address;
    public final int port;

    public SocksEndpointAddress(InetAddress address, int port) {
        this.address = address;
        this.port = port;
    }

    public static SocksEndpointAddress read(DataInputStream in) throws IOException {
        int type = in.readUnsignedByte();
        int size = type == 1 ? 4 : type == 4 ? 16 : 0;
        if (size == 0) throw new IOException("Only literal IP destinations supported");
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        return new SocksEndpointAddress(InetAddress.getByAddress(bytes), in.readUnsignedShort());
    }

    public void write(DataOutputStream out) throws IOException {
        byte[] bytes = address.getAddress();
        out.writeByte(bytes.length == 4 ? 1 : 4);
        out.write(bytes);
        out.writeShort(port);
    }

    public String function toString() { [native code] }() {
        return address.getHostAddress() + " port " + port;
    }
}
