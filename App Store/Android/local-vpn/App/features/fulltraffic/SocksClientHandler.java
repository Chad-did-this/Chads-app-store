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

    private final SocksUsernamePasswordAuthenticator usernamePasswordAuthenticator;
    private final SocksRequestDispatcher requestDispatcher;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final BooleanSupplier isProxyRunning;

    SocksClientHandler(SocksUsernamePasswordAuthenticator usernamePasswordAuthenticator, SocksRequestDispatcher requestDispatcher,
            TrafficForwardingPolicy trafficForwardingPolicy, BooleanSupplier isProxyRunning) {
        this.usernamePasswordAuthenticator = usernamePasswordAuthenticator;
        this.requestDispatcher = requestDispatcher;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.isProxyRunning = isProxyRunning;
    }

    void handleClientConnection(Socket clientSocket) {
        boolean clientAuthenticationSucceeded = false;

        try (Socket clientSocketToClose = clientSocket) {
            clientSocket.setSoTimeout(NetworkLimits.HANDSHAKE_READ_TIMEOUT_MS);

            DataInputStream clientRequestInput = new DataInputStream(clientSocket.getInputStream());
            DataOutputStream clientResponseOutput = new DataOutputStream(clientSocket.getOutputStream());

            if (!usernamePasswordAuthenticator.authenticate(clientRequestInput, clientResponseOutput)) {
                trafficForwardingPolicy.failure(NetworkFailureReason.AUTH_REJECTED);
                return;
            }

            clientAuthenticationSucceeded = true;

            SocksProxyRequest clientProxyRequest = SocksProxyRequest.readClientRequest(clientRequestInput);

            requestDispatcher.dispatchClientRequest(clientSocket, clientRequestInput, clientResponseOutput, clientProxyRequest);
        } catch (EOFException expectedClose) {
            if (isProxyRunning.getAsBoolean()) {
                trafficForwardingPolicy.failure(NetworkFailureReason.EXPECTED_EOF);
            }
        } catch (SocketTimeoutException clientReadTimeout) {
            if (isProxyRunning.getAsBoolean()) {
                trafficForwardingPolicy.failure(clientAuthenticationSucceeded ? NetworkFailureReason.CONNECTION_IO_FAILED
                    : NetworkFailureReason.HANDSHAKE_TIMEOUT);
            }
        } catch (IOException | RuntimeException clientConnectionFailure) {
            if (isProxyRunning.getAsBoolean()) {
                trafficForwardingPolicy.failure(clientAuthenticationSucceeded ? NetworkFailureReason.CONNECTION_IO_FAILED
                    : NetworkFailureReason.MALFORMED_REQUEST);
            }
        }
    }
}
