package com.chads.localvpn.core.resources;

import java.io.Closeable;
import java.io.IOException;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;

public final class SessionResourceRegistry implements Closeable {

    private final List<Lease<?>> registeredResources = new ArrayList<>();
    private boolean registryClosed;

    public static final class Lease<T extends Closeable> implements Closeable {

        private final SessionResourceRegistry owningRegistry;
        private final T ownedResource;

        private Lease(SessionResourceRegistry owningRegistry, T ownedResource) {

            this.owningRegistry = owningRegistry;
            this.ownedResource = ownedResource;
        }

        public T get() {

            return ownedResource;
        }

        @Override
        public void close() throws IOException {

            ownedResource.close();

            synchronized (owningRegistry) {

                owningRegistry.registeredResources.remove(this);
            }
        }
    }

    public <T extends Closeable> Lease<T> registerOwnedSessionResource(T resourceToRegister) throws IOException {

        Lease<T> resourceLease = new Lease<>(this, resourceToRegister);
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

        List<Lease<?>> resourcesToClose;

        synchronized (this) {

            registryClosed = true;

            resourcesToClose = new ArrayList<>(registeredResources);
        }

        ResourceCleanupErrorCollector cleanupErrors = new ResourceCleanupErrorCollector();

        for (Lease<?> resourceLease : resourcesToClose) {

            cleanupErrors.attemptResourceCleanup(resourceLease);
        }

        cleanupErrors.throwCollectedCleanupErrors();
    }
}
