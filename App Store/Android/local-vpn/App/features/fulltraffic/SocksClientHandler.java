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

        if (!isProxyRunning.getAsBoolean()) {
            return;
        }

        boolean clientAuthenticationSucceeded = false;

        try {
            clientSocket.setSoTimeout(NetworkLimits.HANDSHAKE_READ_TIMEOUT_MS);

            DataInputStream clientRequestInput = new DataInputStream(clientSocket.getInputStream());
            DataOutputStream clientResponseOutput = new DataOutputStream(clientSocket.getOutputStream());

            if (!authenticateClientConnection(clientRequestInput, clientResponseOutput)) {
                return;
            }

            clientAuthenticationSucceeded = true;

            SocksProxyRequest clientProxyRequest = SocksProxyRequest.readClientRequest(clientRequestInput);

            if (isProxyRunning.getAsBoolean()) {
                requestDispatcher.dispatchClientRequest(clientSocket, clientRequestInput, clientResponseOutput, clientProxyRequest);
            }
        } catch (EOFException expectedClose) {
            recordFailureIfProxyRunning(NetworkFailureReason.EXPECTED_EOF);
        } catch (SocketTimeoutException clientReadTimeout) {
            recordClientReadTimeout(clientAuthenticationSucceeded);
        } catch (IOException | RuntimeException clientConnectionFailure) {
            recordClientConnectionFailure(clientAuthenticationSucceeded);
        }
    }

    private void recordClientReadTimeout(boolean clientAuthenticationSucceeded) {

        recordFailureIfProxyRunning(clientAuthenticationSucceeded
            ? NetworkFailureReason.CONNECTION_IO_FAILED : NetworkFailureReason.HANDSHAKE_TIMEOUT);
    }

    private void recordClientConnectionFailure(boolean clientAuthenticationSucceeded) {

        recordFailureIfProxyRunning(clientAuthenticationSucceeded
            ? NetworkFailureReason.CONNECTION_IO_FAILED : NetworkFailureReason.MALFORMED_REQUEST);
    }

    private boolean authenticateClientConnection(DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput) throws IOException {

        if (!usernamePasswordAuthenticator.authenticateSocksClientCredentials(clientRequestInput, clientResponseOutput)) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.AUTH_REJECTED);

            return false;
        }

        return true;
    }

    private void recordFailureIfProxyRunning(NetworkFailureReason networkFailureReason) {

        if (isProxyRunning.getAsBoolean()) {

            trafficForwardingPolicy.recordNetworkFailure(networkFailureReason);
        }
    }
}
