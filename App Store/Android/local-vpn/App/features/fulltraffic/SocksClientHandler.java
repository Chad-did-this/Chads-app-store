package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkLimits;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.function.BooleanSupplier;

final class SocksClientHandler {

    private final SocksAuthenticator authenticator;
    private final SocksRequestDispatcher dispatcher;
    private final ForwardingPolicy policy;
    private final BooleanSupplier active;

    SocksClientHandler(SocksAuthenticator authenticator, SocksRequestDispatcher dispatcher,
            ForwardingPolicy policy, BooleanSupplier active) {
        this.authenticator = authenticator;
        this.dispatcher = dispatcher;
        this.policy = policy;
        this.active = active;
    }

    void handle(Socket client) {
        boolean authenticated = false;

        try (Socket ignored = client) {
            client.setSoTimeout(NetworkLimits.HANDSHAKE_READ_TIMEOUT_MS);
            DataInputStream input = new DataInputStream(client.getInputStream());
            DataOutputStream output = new DataOutputStream(client.getOutputStream());

            if (!authenticator.authenticate(input, output)) {
                policy.failure(FailureReason.AUTH_REJECTED);
                return;
            }

            authenticated = true;
            SocksRequest request = SocksRequest.read(input);
            dispatcher.dispatch(client, input, output, request);
        } catch (EOFException expectedClose) {
            if (active.getAsBoolean()) {
                policy.failure(FailureReason.EXPECTED_EOF);
            }
        } catch (SocketTimeoutException timeout) {
            if (active.getAsBoolean()) {
                policy.failure(authenticated ? FailureReason.CONNECTION_IO_FAILED
                    : FailureReason.HANDSHAKE_TIMEOUT);
            }
        } catch (IOException | RuntimeException failure) {
            if (active.getAsBoolean()) {
                policy.failure(authenticated ? FailureReason.CONNECTION_IO_FAILED
                    : FailureReason.MALFORMED_REQUEST);
            }
        }
    }
}
