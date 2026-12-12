package com.chads.localvpn.forward;

import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.ResourceReleaseOperation;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

final class SocksConnectionAdmission {

    private final Semaphore availableConnectionSlots;
    private final Map<Socket, SessionResourceRegistry.OwnedResourceLease<Socket>> admittedClients = new ConcurrentHashMap<>();
    private final SessionResourceRegistry admittedSocketResources = new SessionResourceRegistry();

    SocksConnectionAdmission(int maximumClientConnections) {

        availableConnectionSlots = new Semaphore(maximumClientConnections);
    }

    boolean tryAdmitClientConnection(Socket clientSocket) {

        if (!admittedSocketResources.isAcceptingResourceAcquisitions() || !availableConnectionSlots.tryAcquire()) {
            return false;
        }

        try {
            admittedClients.put(clientSocket, admittedSocketResources.registerOwnedSessionResource(clientSocket));
            return true;
        } catch (IOException canceledAdmission) {
            availableConnectionSlots.release();
            return false;
        }
    }

    void releaseAdmittedClientConnection(Socket clientSocket) throws IOException {

        SessionResourceRegistry.OwnedResourceLease<Socket> clientResource = admittedClients.get(clientSocket);

        if (clientResource == null) {
            return;
        }

        CompletableFuture<Void> clientRelease = clientResource.requestResourceCleanup()
            .thenRun(() -> releaseConfirmedClientSlot(clientSocket, clientResource));

        try {
            ResourceReleaseOperation.awaitReleaseCompletion(clientRelease, NetworkLimits.WORKER_STOP_TIMEOUT_MS);
        } catch (IOException incompleteRelease) {
            admittedSocketResources.requestResourceCleanup();
            throw incompleteRelease;
        }
    }

    private void releaseConfirmedClientSlot(Socket clientSocket, SessionResourceRegistry.OwnedResourceLease<Socket> clientResource) {

        if (admittedClients.remove(clientSocket, clientResource)) {
            availableConnectionSlots.release();
        }
    }

    boolean isClientAdmissionHealthy() {

        return admittedSocketResources.isAcceptingResourceAcquisitions();
    }

    CompletableFuture<Void> requestAdmittedClientCleanup() {

        return admittedSocketResources.requestResourceCleanup().thenRun(() -> {
            for (Map.Entry<Socket, SessionResourceRegistry.OwnedResourceLease<Socket>> client : admittedClients.entrySet()) {
                releaseConfirmedClientSlot(client.getKey(), client.getValue());
            }
        });
    }
}
