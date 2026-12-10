package com.chads.localvpn.forward;

import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

final class SocksConnectionAdmission {

    private final Semaphore slots;
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();

    SocksConnectionAdmission(int capacity) {
        slots = new Semaphore(capacity);
    }

    boolean admit(Socket client) {
        if (!slots.tryAcquire()) {
            return false;
        }
        clients.add(client);
        return true;
    }

    void remove(Socket client) {
        clients.remove(client);
    }

    void releaseSlot() {
        slots.release();
    }

    void release(Socket client) {
        remove(client);
        releaseSlot();
    }

    Iterable<Socket> clients() {
        return clients;
    }
}
