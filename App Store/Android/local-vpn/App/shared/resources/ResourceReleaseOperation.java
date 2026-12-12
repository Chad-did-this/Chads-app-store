package com.chads.localvpn.core.resources;

import com.chads.localvpn.data.NetworkLimits;
import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ResourceReleaseOperation {

    private static final Executor RELEASE_WORKERS = new ThreadPoolExecutor(
        NetworkLimits.RESOURCE_RELEASE_WORKERS, NetworkLimits.RESOURCE_RELEASE_WORKERS,
        0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(NetworkLimits.RESOURCE_RELEASE_QUEUE_CAPACITY), operation -> {
            Thread releaseWorker = new Thread(operation, "vpn-resource-release");
            releaseWorker.setDaemon(true);
            return releaseWorker;
        });

    private final Closeable ownedResource;
    private final Runnable recordConfirmedRelease;
    private final Executor releaseWorker;
    private final AtomicBoolean releaseRequested = new AtomicBoolean();
    private final CompletableFuture<Void> releaseResult = new CompletableFuture<>();

    ResourceReleaseOperation(Closeable ownedResource, Runnable recordConfirmedRelease, Executor releaseWorker) {

        this.ownedResource = ownedResource;
        this.recordConfirmedRelease = recordConfirmedRelease;
        this.releaseWorker = releaseWorker;
    }

    static Executor getSharedReleaseWorkers() {

        return RELEASE_WORKERS;
    }

    boolean hasReleaseFailed() {

        return releaseResult.isCompletedExceptionally();
    }

    CompletableFuture<Void> requestResourceRelease() {

        if (!releaseRequested.compareAndSet(false, true)) {
            return releaseResult;
        }

        try {
            if (ownedResource instanceof AsyncResourceCleanup) {
                ((AsyncResourceCleanup) ownedResource).requestResourceCleanup()
                    .whenComplete((ignored, failure) -> finishResourceRelease(failure));
            } else {
                releaseWorker.execute(this::releaseOwnedResource);
            }
        } catch (RuntimeException | LinkageError schedulingFailure) {
            finishResourceRelease(schedulingFailure);
        }

        return releaseResult;
    }

    private void releaseOwnedResource() {

        try {
            ownedResource.close();
            finishResourceRelease(null);
        } catch (Exception | LinkageError releaseFailure) {
            finishResourceRelease(releaseFailure);
        }
    }

    private void finishResourceRelease(Throwable releaseFailure) {

        if (releaseFailure != null) {
            releaseResult.completeExceptionally(releaseFailure);
            return;
        }

        recordConfirmedRelease.run();
        releaseResult.complete(null);
    }

    public static CompletableFuture<Void> combineReleaseResults(List<CompletableFuture<Void>> releaseResults) {

        return CompletableFuture.allOf(releaseResults.toArray(new CompletableFuture<?>[0])).handle((ignored, failure) -> {
            IOException combinedFailure = new IOException("Independent resource cleanup incomplete");

            for (CompletableFuture<Void> releaseResult : releaseResults) {
                try {
                    releaseResult.join();
                } catch (CompletionException | CancellationException releaseFailure) {
                    combinedFailure.addSuppressed(releaseFailure instanceof CompletionException
                        ? releaseFailure.getCause() : releaseFailure);
                }
            }

            if (combinedFailure.getSuppressed().length > 0) {
                throw new CompletionException(combinedFailure);
            }

            return null;
        });
    }

    public static void awaitReleaseCompletion(CompletableFuture<Void> releaseResult, long timeoutMilliseconds) throws IOException {

        try {
            releaseResult.get(timeoutMilliseconds, TimeUnit.MILLISECONDS);
        } catch (CancellationException canceledObservation) {
            throw new IOException("Resource release observation canceled; ownership retained", canceledObservation);
        } catch (TimeoutException releasePending) {
            throw new IOException("Resource release pending; ownership retained", releasePending);
        } catch (InterruptedException interruptedWait) {
            Thread.currentThread().interrupt();
            throw new IOException("Resource release wait interrupted; ownership retained", interruptedWait);
        } catch (ExecutionException releaseFailure) {
            IOException retainedFailure = new IOException("Resource release failed; ownership retained", releaseFailure.getCause());
            retainedFailure.addSuppressed(releaseFailure.getCause());
            throw retainedFailure;
        }
    }
}
