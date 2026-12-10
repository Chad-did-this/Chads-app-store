package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class SocksUsernamePasswordAuthenticator {
    private final byte[] expectedUser = "localvpn".getBytes(StandardCharsets.US_ASCII);
    private final byte[] expectedPassword;

    public SocksUsernamePasswordAuthenticator(String password) {
        expectedPassword = password.getBytes(StandardCharsets.US_ASCII);
    }

    public boolean authenticate(DataInputStream input, DataOutputStream output) throws IOException {
        if (input.readUnsignedByte() != 5) {
            throw new IOException("Invalid SOCKS version");
        }

        int count = input.readUnsignedByte();
        boolean supported = false;

        for (int index = 0; index < count; index++) {
            supported |= input.readUnsignedByte() == 2;
        }

        output.write(new byte[] {5, (byte) (supported ? 2 : 255)});
        output.flush();

        if (!supported) {
            return false;
        }
        if (input.readUnsignedByte() != 1) {
            throw new IOException("Invalid authentication version");
        }

        byte[] user = new byte[input.readUnsignedByte()];
        input.readFully(user);
        byte[] password = new byte[input.readUnsignedByte()];
        input.readFully(password);
        boolean validUser = MessageDigest.isEqual(user, expectedUser);
        boolean validPassword = MessageDigest.isEqual(password, expectedPassword);
        boolean accepted = validUser & validPassword;
        output.write(new byte[] {1, (byte) (accepted ? 0 : 1)});
        output.flush();
        return accepted;
    }
}
