package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.ResourceReleaseOperation;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class SocksConnectionAdmission {

    private static final class AdmittedClient {

        final SessionResourceRegistry.OwnedResourceLease<Socket> socketResource;
        boolean activeConnection;

        AdmittedClient(SessionResourceRegistry.OwnedResourceLease<Socket> socketResource) {

            this.socketResource = socketResource;
        }
    }

    private final int maximumPendingConnections;
    private final int maximumActiveConnections;
    private int pendingConnectionCount;
    private int activeConnectionCount;
    private final Map<Socket, AdmittedClient> admittedClients = new HashMap<>();
    private final SessionResourceRegistry admittedSocketResources = new SessionResourceRegistry();

    SocksConnectionAdmission(int maximumClientConnections) {

        this(maximumClientConnections, maximumClientConnections);
    }

    SocksConnectionAdmission(int maximumPendingConnections, int maximumActiveConnections) {

        if (maximumPendingConnections <= 0 || maximumActiveConnections <= 0) {
            throw new IllegalArgumentException("Positive pending and active connection limits required");
        }

        this.maximumPendingConnections = maximumPendingConnections;
        this.maximumActiveConnections = maximumActiveConnections;
    }

    synchronized boolean tryAdmitClientConnection(Socket clientSocket) {

        if (!isClientAdmissionHealthy() || pendingConnectionCount >= maximumPendingConnections
                || admittedClients.containsKey(clientSocket)) {
            return false;
        }

        try {
            admittedClients.put(clientSocket, new AdmittedClient(
                admittedSocketResources.registerOwnedSessionResource(clientSocket)));
            pendingConnectionCount++;
            return true;
        } catch (IOException canceledAdmission) {
            return false;
        }
    }

    synchronized boolean tryActivateClientConnection(Socket clientSocket) {

        AdmittedClient admittedClient = admittedClients.get(clientSocket);

        if (!isClientAdmissionHealthy() || admittedClient == null || admittedClient.activeConnection
                || activeConnectionCount >= maximumActiveConnections) {
            return false;
        }

        admittedClient.activeConnection = true;
        pendingConnectionCount--;
        activeConnectionCount++;
        return true;
    }

    void releaseAdmittedClientConnection(Socket clientSocket) throws IOException {

        AdmittedClient admittedClient;

        synchronized (this) {
            admittedClient = admittedClients.get(clientSocket);
        }

        if (admittedClient == null) {
            return;
        }

        CompletableFuture<Void> clientRelease = admittedClient.socketResource.requestResourceCleanup()
            .thenRun(() -> releaseConfirmedClientSlot(clientSocket, admittedClient));

        try {
            ResourceReleaseOperation.awaitReleaseCompletion(clientRelease, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
        } catch (IOException incompleteRelease) {
            admittedSocketResources.requestResourceCleanup();
            throw incompleteRelease;
        }
    }

    private synchronized void releaseConfirmedClientSlot(Socket clientSocket, AdmittedClient admittedClient) {

        if (!admittedClients.remove(clientSocket, admittedClient)) {
            return;
        }

        if (admittedClient.activeConnection) {
            activeConnectionCount--;
        } else {
            pendingConnectionCount--;
        }
    }

    boolean isClientAdmissionHealthy() {

        return admittedSocketResources.isAcceptingResourceAcquisitions();
    }

    CompletableFuture<Void> requestAdmittedClientCleanup() {

        return admittedSocketResources.requestResourceCleanup().thenRun(() -> {
            synchronized (this) {
                admittedClients.clear();
                pendingConnectionCount = 0;
                activeConnectionCount = 0;
            }
        });
    }
}
