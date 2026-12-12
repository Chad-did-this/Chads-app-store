package com.chads.localvpn.forward;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.core.concurrency.SocketReadDeadline;
import com.chads.localvpn.core.concurrency.SocketWriteDeadline;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.function.BooleanSupplier;

final class SocksClientHandler {

    private static final int SOCKS_GENERAL_FAILURE = 1;
    private static final int NO_BOUND_PORT = 0;

    private final SocksUsernamePasswordAuthenticator usernamePasswordAuthenticator;
    private final SocksRequestDispatcher requestDispatcher;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final BooleanSupplier isProxyRunning;
    private final SocksConnectionAdmission connectionAdmission;
    private final ExecutorService activeConnectionWorkers;

    SocksClientHandler(SocksUsernamePasswordAuthenticator usernamePasswordAuthenticator, SocksRequestDispatcher requestDispatcher,
            TrafficForwardingPolicy trafficForwardingPolicy, BooleanSupplier isProxyRunning,
            SocksConnectionAdmission connectionAdmission, ExecutorService activeConnectionWorkers) {

        this.connectionAdmission = connectionAdmission;
        this.activeConnectionWorkers = activeConnectionWorkers;
        this.usernamePasswordAuthenticator = usernamePasswordAuthenticator;
        this.requestDispatcher = requestDispatcher;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.isProxyRunning = isProxyRunning;
    }

    boolean handleClientConnection(Socket clientSocket) {

        return handleClientConnection(clientSocket, System.nanoTime());
    }

    boolean handleClientConnection(Socket clientSocket, long arrivalNanoseconds) {

        if (!isProxyRunning.getAsBoolean()) {
            return false;
        }

        boolean clientAuthenticationSucceeded = false;

        try {
            long remainingNanoseconds = TimeUnit.MILLISECONDS.toNanos(NetworkLimits.HANDSHAKE_READ_TIMEOUT_MS)
                - (System.nanoTime() - arrivalNanoseconds);

            if (remainingNanoseconds <= 0) {
                throw new SocketTimeoutException("Handshake arrival deadline expired");
            }

            int remainingMilliseconds = (int) (1 + (remainingNanoseconds - 1) / TimeUnit.MILLISECONDS.toNanos(1));
            SocketReadDeadline handshakeInput = new SocketReadDeadline(
                clientSocket.getInputStream(), clientSocket, remainingMilliseconds);

            DataInputStream clientRequestInput = new DataInputStream(handshakeInput);
            DataOutputStream clientResponseOutput = new DataOutputStream(clientSocket.getOutputStream());

            if (!authenticateClientConnection(clientRequestInput, clientResponseOutput)) {
                return false;
            }

            clientAuthenticationSucceeded = true;

            SocksProxyRequest clientProxyRequest = SocksProxyRequest.readClientRequest(clientRequestInput);

            handshakeInput.finishReadDeadline();

            if (!isProxyRunning.getAsBoolean()) {
                return false;
            }

            if (!connectionAdmission.tryActivateClientConnection(clientSocket)) {
                recordFailureIfProxyRunning(NetworkFailureReason.ADMISSION_FULL);
                SocksProtocolReplyWriter.sendSocksProtocolReply(clientResponseOutput, SOCKS_GENERAL_FAILURE,
                    new SocksEndpointAddress(LocalSocksServer.LOCAL_SOCKS_PROXY_IPV4_ADDRESS, NO_BOUND_PORT));
                return false;
            }

            try {
                activeConnectionWorkers.execute(() -> dispatchConnectionAndRelease(
                    clientSocket, clientRequestInput, clientResponseOutput, clientProxyRequest));
                return true;
            } catch (RejectedExecutionException rejectedConnection) {
                recordFailureIfProxyRunning(NetworkFailureReason.ADMISSION_FULL);
                return false;
            }
        } catch (EOFException expectedClose) {
            recordFailureIfProxyRunning(NetworkFailureReason.EXPECTED_EOF);
        } catch (SocketTimeoutException clientReadTimeout) {
            recordClientReadTimeout();
        } catch (IOException | RuntimeException clientConnectionFailure) {
            recordClientConnectionFailure(clientAuthenticationSucceeded);
        }

        return false;
    }

    private void dispatchConnectionAndRelease(Socket clientSocket, DataInputStream clientRequestInput,
            DataOutputStream clientResponseOutput, SocksProxyRequest clientProxyRequest) {

        try {
            if (isProxyRunning.getAsBoolean()) {
                requestDispatcher.dispatchClientRequest(clientSocket, clientRequestInput, clientResponseOutput, clientProxyRequest);
            }
        } catch (SocketWriteDeadline.WriteTimedOutException recordedWriteTimeout) {
        } catch (SocketTimeoutException clientDnsReadTimeout) {
            recordFailureIfProxyRunning(NetworkFailureReason.DNS_CLIENT_READ_TIMEOUT);
        } catch (EOFException expectedClose) {
            recordFailureIfProxyRunning(NetworkFailureReason.EXPECTED_EOF);
        } catch (IOException | RuntimeException connectionFailure) {
            if (!clientSocket.isClosed()) {
                recordFailureIfProxyRunning(NetworkFailureReason.CONNECTION_IO_FAILED);
            }
        } finally {
            try {
                connectionAdmission.releaseAdmittedClientConnection(clientSocket);
            } catch (IOException incompleteClose) {
                recordFailureIfProxyRunning(NetworkFailureReason.CONNECTION_IO_FAILED);
            }
        }
    }

    private void recordClientReadTimeout() {

        recordFailureIfProxyRunning(NetworkFailureReason.HANDSHAKE_TIMEOUT);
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
