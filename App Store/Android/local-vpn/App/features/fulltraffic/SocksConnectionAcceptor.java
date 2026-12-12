package com.chads.localvpn.forward;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;

final class SocksConnectionAcceptor implements Runnable {

    private final ServerSocket clientConnectionListener;
    private final ExecutorService clientConnectionWorkers;
    private final SocksConnectionAdmission connectionAdmission;
    private final SocksClientHandler clientConnectionHandler;
    private final TrafficForwardingPolicy trafficForwardingPolicy;
    private final BooleanSupplier isProxyRunning;

    SocksConnectionAcceptor(ServerSocket clientConnectionListener, ExecutorService clientConnectionWorkers,
            SocksConnectionAdmission connectionAdmission, SocksClientHandler clientConnectionHandler,
            TrafficForwardingPolicy trafficForwardingPolicy, BooleanSupplier isProxyRunning) {
        this.clientConnectionListener = clientConnectionListener;
        this.clientConnectionWorkers = clientConnectionWorkers;
        this.connectionAdmission = connectionAdmission;
        this.clientConnectionHandler = clientConnectionHandler;
        this.trafficForwardingPolicy = trafficForwardingPolicy;
        this.isProxyRunning = isProxyRunning;
    }

    @Override
    public void run() {

        while (isProxyRunning.getAsBoolean()) {
            try {
                Socket clientSocket = clientConnectionListener.accept();

                if (!isProxyRunning.getAsBoolean()) {
                    clientSocket.close();
                    break;
                }

                if (!connectionAdmission.tryAdmitClientConnection(clientSocket)) {
                    rejectConnectionBecauseAdmissionIsFull(clientSocket);
                    continue;
                }

                submitAdmittedConnectionToWorker(clientSocket, System.nanoTime());
            } catch (IOException listenerFailure) {
                if (isProxyRunning.getAsBoolean()) {
                    trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.PROXY_LISTENER_FAILED);
                }
                break;
            }
        }
    }

    private void submitAdmittedConnectionToWorker(Socket clientSocket, long arrivalNanoseconds) throws IOException {

        try {

            clientConnectionWorkers.execute(() -> handleConnectionAndReleaseSlot(clientSocket, arrivalNanoseconds));

        } catch (RejectedExecutionException workerRejectedConnection) {

            trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.ADMISSION_FULL);
            connectionAdmission.releaseAdmittedClientConnection(clientSocket);
        }
    }

    private void handleConnectionAndReleaseSlot(Socket clientSocket, long arrivalNanoseconds) {

        boolean handedToActiveWorker = false;

        try {
            handedToActiveWorker = clientConnectionHandler.handleClientConnection(clientSocket, arrivalNanoseconds);
        } finally {
            if (!handedToActiveWorker) {
                releaseClientConnection(clientSocket);
            }
        }
    }

    private void releaseClientConnection(Socket clientSocket) {

        try {
            connectionAdmission.releaseAdmittedClientConnection(clientSocket);
        } catch (IOException incompleteClientRelease) {
            if (isProxyRunning.getAsBoolean()) {
                trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.CONNECTION_IO_FAILED);
            }
        }
    }

    private void rejectConnectionBecauseAdmissionIsFull(Socket clientSocket) throws IOException {

        trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.ADMISSION_FULL);

        clientSocket.close();
    }
}
