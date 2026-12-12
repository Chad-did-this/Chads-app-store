package com.chads.localvpn.core.resources;

import com.chads.localvpn.data.NetworkLimits;
import java.io.Closeable;
import java.io.IOException;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

public final class SessionResourceRegistry implements AsyncResourceCleanup {

    private final List<OwnedResourceLease<?>> registeredResources = new ArrayList<>();
    private final Executor resourceReleaseWorker;
    private final long releaseWaitMilliseconds;
    private boolean registryClosed;
    private int pendingAcquisitionCount;

    public SessionResourceRegistry() {

        this(ResourceReleaseOperation.getSharedReleaseWorkers(), NetworkLimits.WORKER_STOP_TIMEOUT_MS);
    }

    public SessionResourceRegistry(Executor resourceReleaseWorker, long releaseWaitMilliseconds) {

        if (releaseWaitMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive resource release wait required");
        }

        this.resourceReleaseWorker = Objects.requireNonNull(resourceReleaseWorker);
        this.releaseWaitMilliseconds = releaseWaitMilliseconds;
    }

    public interface ResourceFactory<T extends Closeable> {

        T acquireResource() throws IOException;
    }

    public static final class OwnedResourceLease<T extends Closeable> implements AsyncResourceCleanup {

        private final SessionResourceRegistry owningRegistry;
        private final T ownedResource;
        private ResourceReleaseOperation releaseOperation;
        private boolean resourceReleased;

        private OwnedResourceLease(SessionResourceRegistry owningRegistry, T ownedResource) {

            this.owningRegistry = owningRegistry;
            this.ownedResource = ownedResource;
        }

        public T getOwnedResource() {

            return ownedResource;
        }

        @Override
        public CompletableFuture<Void> requestResourceCleanup() {

            ResourceReleaseOperation currentReleaseOperation;

            synchronized (this) {
                if (resourceReleased) {
                    return CompletableFuture.completedFuture(null);
                }

                if (releaseOperation == null || releaseOperation.hasReleaseFailed()) {
                    releaseOperation = new ResourceReleaseOperation(ownedResource,
                        this::recordConfirmedResourceRelease, owningRegistry.resourceReleaseWorker);
                }

                currentReleaseOperation = releaseOperation;
            }

            return currentReleaseOperation.requestResourceRelease();
        }

        private void recordConfirmedResourceRelease() {

            synchronized (this) {
                resourceReleased = true;
            }

            synchronized (owningRegistry) {
                owningRegistry.registeredResources.remove(this);
            }
        }

        @Override
        public void close() throws IOException {

            try {
                ResourceReleaseOperation.awaitReleaseCompletion(requestResourceCleanup(), owningRegistry.releaseWaitMilliseconds);
            } catch (IOException incompleteRelease) {
                owningRegistry.stopResourceAcquisitions();
                throw incompleteRelease;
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

    public <T extends Closeable> OwnedResourceLease<T> registerOwnedSessionResource(T resourceToRegister) throws IOException {

        OwnedResourceLease<T> resourceLease = new OwnedResourceLease<>(this, Objects.requireNonNull(resourceToRegister));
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

    public synchronized boolean isAcceptingResourceAcquisitions() {

        return !registryClosed;
    }

    private synchronized void stopResourceAcquisitions() {

        registryClosed = true;
    }

    public synchronized int getPendingAcquisitionCount() {

        return pendingAcquisitionCount;
    }

    public synchronized int getRetainedResourceCount() {

        return registeredResources.size();
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        List<OwnedResourceLease<?>> resourcesToRelease;

        synchronized (this) {
            registryClosed = true;
            resourcesToRelease = new ArrayList<>(registeredResources);
        }

        List<CompletableFuture<Void>> releaseResults = new ArrayList<>();

        for (OwnedResourceLease<?> resourceLease : resourcesToRelease) {
            releaseResults.add(resourceLease.requestResourceCleanup());
        }

        return ResourceReleaseOperation.combineReleaseResults(releaseResults).thenRun(this::confirmAllResourcesReleased);
    }

    private synchronized void confirmAllResourcesReleased() {

        if (pendingAcquisitionCount > 0 || !registeredResources.isEmpty()) {
            throw new CompletionException(new IOException("Session resources or acquisitions remain owned"));
        }
    }

    @Override
    public void close() throws IOException {

        ResourceReleaseOperation.awaitReleaseCompletion(requestResourceCleanup(), releaseWaitMilliseconds);
    }
}
