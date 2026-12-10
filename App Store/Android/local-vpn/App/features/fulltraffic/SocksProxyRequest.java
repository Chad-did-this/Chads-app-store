package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.IOException;

final class SocksProxyRequest {

    private static final int SOCKS_PROTOCOL_VERSION = 5;
    private static final int EXPECTED_RESERVED_BYTE = 0;

    final int commandCode;
    final SocksEndpointAddress destinationEndpoint;

    private SocksProxyRequest(int commandCode, SocksEndpointAddress destinationEndpoint) {

        this.commandCode = commandCode;
        this.destinationEndpoint = destinationEndpoint;
    }

    static SocksProxyRequest readClientRequest(DataInputStream clientRequestInput) throws IOException {

        if (clientRequestInput.readUnsignedByte() != SOCKS_PROTOCOL_VERSION) {
            throw new IOException("Invalid request");
        }

        int commandCode = clientRequestInput.readUnsignedByte();

        if (clientRequestInput.readUnsignedByte() != EXPECTED_RESERVED_BYTE) {
            throw new IOException("Invalid reserved byte");
        }

        SocksEndpointAddress destinationEndpoint =
            SocksEndpointAddress.readSocksEndpointAddress(clientRequestInput);

        return new SocksProxyRequest(commandCode, destinationEndpoint);
    }
}
