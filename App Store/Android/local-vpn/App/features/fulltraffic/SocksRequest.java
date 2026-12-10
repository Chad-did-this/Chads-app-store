package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.IOException;

final class SocksRequest {

    final int command;
    final SocksAddress target;

    private SocksRequest(int command, SocksAddress target) {
        this.command = command;
        this.target = target;
    }

    static SocksRequest read(DataInputStream input) throws IOException {
        if (input.readUnsignedByte() != 5) {
            throw new IOException("Invalid request");
        }

        int command = input.readUnsignedByte();

        if (input.readUnsignedByte() != 0) {
            throw new IOException("Invalid reserved byte");
        }

        return new SocksRequest(command, SocksAddress.read(input));
    }
}
