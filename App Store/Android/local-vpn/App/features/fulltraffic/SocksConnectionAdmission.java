package com.chads.localvpn.forward;

import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

final class SocksConnectionAdmission {

    private final Semaphore availableConnectionSlots;
    private final Set<Socket> admittedClientSockets = ConcurrentHashMap.newKeySet();

    SocksConnectionAdmission(int maximumClientConnections) {

        availableConnectionSlots = new Semaphore(maximumClientConnections);
    }

    boolean tryAdmitClientConnection(Socket clientSocket) {

        if (!availableConnectionSlots.tryAcquire()) {
            return false;
        }

        admittedClientSockets.add(clientSocket);

        return true;
    }

    void unregisterClientConnection(Socket clientSocket) {

        admittedClientSockets.remove(clientSocket);
    }

    void releaseConnectionSlot() {

        availableConnectionSlots.release();
    }

    void releaseAdmittedClientConnection(Socket clientSocket) {

        unregisterClientConnection(clientSocket);

        releaseConnectionSlot();
    }

    Iterable<Socket> getAdmittedClientSockets() {

        return admittedClientSockets;
    }
}
