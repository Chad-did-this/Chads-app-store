package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.IOException;

final class SocksProxyRequest {

    final int command;
    final SocksEndpointAddress target;

    private SocksProxyRequest(int command, SocksEndpointAddress target) {
        this.command = command;
        this.target = target;
    }

    static SocksProxyRequest read(DataInputStream input) throws IOException {
        if (input.readUnsignedByte() != 5) {
            throw new IOException("Invalid request");
        }

        int command = input.readUnsignedByte();

        if (input.readUnsignedByte() != 0) {
            throw new IOException("Invalid reserved byte");
        }

        return new SocksProxyRequest(command, SocksEndpointAddress.read(input));
    }
}
