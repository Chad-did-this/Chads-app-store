package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class SocksUsernamePasswordAuthenticator {

    private final byte[] expectedUsername = "localvpn".getBytes(StandardCharsets.US_ASCII);
    private final byte[] expectedPassword;

    public SocksUsernamePasswordAuthenticator(String proxyAuthenticationPassword) {

        expectedPassword = proxyAuthenticationPassword.getBytes(StandardCharsets.US_ASCII);
    }

    private static final int SOCKS_PROTOCOL_VERSION = 5;
    private static final int USERNAME_PASSWORD_METHOD = 2;
    private static final int NO_ACCEPTABLE_METHOD = 255;
    private static final int AUTHENTICATION_PROTOCOL_VERSION = 1;
    private static final int AUTHENTICATION_SUCCEEDED = 0;
    private static final int AUTHENTICATION_REJECTED = 1;

    public boolean authenticateSocksClientCredentials(DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput) throws IOException {

        if (clientRequestInput.readUnsignedByte() != SOCKS_PROTOCOL_VERSION) {
            throw new IOException("Invalid SOCKS version");
        }

        boolean supportsUsernamePasswordAuthentication =
            readOfferedAuthenticationMethods(clientRequestInput);

        sendAuthenticationMethodSelection(clientResponseOutput, supportsUsernamePasswordAuthentication);

        if (!supportsUsernamePasswordAuthentication) {
            return false;
        }

        if (clientRequestInput.readUnsignedByte() != AUTHENTICATION_PROTOCOL_VERSION) {
            throw new IOException("Invalid authentication version");
        }

        byte[] suppliedUsername = readCredentialBytes(clientRequestInput);
        byte[] suppliedPassword = readCredentialBytes(clientRequestInput);

        boolean usernameMatches = MessageDigest.isEqual(suppliedUsername, expectedUsername);
        boolean passwordMatches = MessageDigest.isEqual(suppliedPassword, expectedPassword);
        boolean authenticationAccepted = usernameMatches & passwordMatches;

        sendAuthenticationResult(clientResponseOutput, authenticationAccepted);

        return authenticationAccepted;
    }

    private boolean readOfferedAuthenticationMethods(DataInputStream clientRequestInput)
            throws IOException {

        int numberOfOfferedMethods = clientRequestInput.readUnsignedByte();
        boolean supportsUsernamePasswordAuthentication = false;

        for (int methodIndex = 0; methodIndex < numberOfOfferedMethods; methodIndex++) {

            supportsUsernamePasswordAuthentication |=
                clientRequestInput.readUnsignedByte() == USERNAME_PASSWORD_METHOD;
        }

        return supportsUsernamePasswordAuthentication;
    }

    private void sendAuthenticationMethodSelection(DataOutputStream clientResponseOutput,
            boolean supportsUsernamePasswordAuthentication) throws IOException {

        clientResponseOutput.write(new byte[] {
            SOCKS_PROTOCOL_VERSION,
            (byte) (supportsUsernamePasswordAuthentication
                ? USERNAME_PASSWORD_METHOD : NO_ACCEPTABLE_METHOD)
        });

        clientResponseOutput.flush();
    }

    private byte[] readCredentialBytes(DataInputStream clientRequestInput) throws IOException {

        byte[] credentialBytes = new byte[clientRequestInput.readUnsignedByte()];

        clientRequestInput.readFully(credentialBytes);

        return credentialBytes;
    }

    private void sendAuthenticationResult(DataOutputStream clientResponseOutput,
            boolean authenticationAccepted) throws IOException {

        clientResponseOutput.write(new byte[] {
            AUTHENTICATION_PROTOCOL_VERSION,
            (byte) (authenticationAccepted ? AUTHENTICATION_SUCCEEDED : AUTHENTICATION_REJECTED)
        });

        clientResponseOutput.flush();
    }
}
