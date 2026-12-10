package com.chads.localvpn.core.resources;

import java.io.Closeable;
import java.io.IOException;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;

public final class SessionResourceRegistry implements Closeable {
    private final List<Lease<?>> owned = new ArrayList<>();
    private boolean closed;

    public static final class Lease<T extends Closeable> implements Closeable {
        private final SessionResourceRegistry owner;
        private final T resource;

        private Lease(SessionResourceRegistry owner, T resource) {
            this.owner = owner;
            this.resource = resource;
        }

        public T get() { return resource; }

        public void close() throws IOException {
            resource.close();
            synchronized (owner) { owner.owned.remove(this); }
        }
    }

    public <T extends Closeable> Lease<T> track(T resource) throws IOException {
        Lease<T> lease = new Lease<>(this, resource);
        boolean canceled;
        synchronized (this) {
            owned.add(lease);
            canceled = closed;
        }
        if (canceled) {
            lease.close();
            throw new SocketException("Session resources closed");
        }
        return lease;
    }

    public synchronized int retained() { return owned.size(); }

    public void close() throws IOException {
        List<Lease<?>> closing;
        synchronized (this) {
            closed = true;
            closing = new ArrayList<>(owned);
        }
        ResourceCleanupErrorCollector cleanup = new ResourceCleanupErrorCollector();
        for (Lease<?> lease : closing) cleanup.attempt(lease);
        cleanup.throwIfAny();
    }
}
