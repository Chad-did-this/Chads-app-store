package com.chads.localvpn.core.resources;

import java.io.Closeable;
import java.io.IOException;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;

public final class SessionResourceRegistry implements Closeable {

    private final List<OwnedResourceLease<?>> registeredResources = new ArrayList<>();
    private boolean registryClosed;
    private int pendingAcquisitionCount;

    public interface ResourceFactory<T extends Closeable> {

        T acquireResource() throws IOException;
    }

    public static final class OwnedResourceLease<T extends Closeable> implements Closeable {

        private final SessionResourceRegistry owningRegistry;
        private final T ownedResource;
        private boolean resourceReleased;

        private OwnedResourceLease(SessionResourceRegistry owningRegistry, T ownedResource) {

            this.owningRegistry = owningRegistry;
            this.ownedResource = ownedResource;
        }

        public T getOwnedResource() {

            return ownedResource;
        }

        @Override
        public synchronized void close() throws IOException {

            if (resourceReleased) {
                return;
            }

            ownedResource.close();
            resourceReleased = true;

            synchronized (owningRegistry) {

                owningRegistry.registeredResources.remove(this);
            }
        }
    }

    public <T extends Closeable> OwnedResourceLease<T> acquireOwnedSessionResource(ResourceFactory<T> resourceFactory)
            throws IOException {

        synchronized (this) {

            if (registryClosed) {
                throw new SocketException("Session resources closed");
            }

            pendingAcquisitionCount++;
        }

        try {
            return registerOwnedSessionResource(resourceFactory.acquireResource());
        } finally {
            synchronized (this) {
                pendingAcquisitionCount--;
            }
        }
    }

    public synchronized int getPendingAcquisitionCount() {

        return pendingAcquisitionCount;
    }

    public <T extends Closeable> OwnedResourceLease<T> registerOwnedSessionResource(T resourceToRegister) throws IOException {

        OwnedResourceLease<T> resourceLease = new OwnedResourceLease<>(this, resourceToRegister);
        boolean registryWasAlreadyClosed;

        synchronized (this) {

            registeredResources.add(resourceLease);

            registryWasAlreadyClosed = registryClosed;
        }

        if (registryWasAlreadyClosed) {

            resourceLease.close();

            throw new SocketException("Session resources closed");
        }

        return resourceLease;
    }

    public synchronized int getRetainedResourceCount() {

        return registeredResources.size();
    }

    @Override
    public void close() throws IOException {

        List<OwnedResourceLease<?>> resourcesToClose;

        synchronized (this) {

            registryClosed = true;

            resourcesToClose = new ArrayList<>(registeredResources);
        }

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();

        for (OwnedResourceLease<?> resourceLease : resourcesToClose) {

            cleanupErrors.attemptResourceCleanup(resourceLease);
        }

        synchronized (this) {

            if (pendingAcquisitionCount > 0 || !registeredResources.isEmpty()) {
                cleanupErrors.attemptResourceCleanup(() -> {
                    throw new IOException("Session resources or acquisitions remain owned");
                });
            }
        }

        cleanupErrors.throwCollectedCleanupErrors();
    }
}
