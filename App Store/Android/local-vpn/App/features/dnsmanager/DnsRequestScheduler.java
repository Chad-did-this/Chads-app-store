package com.chads.localvpn.dns;

import com.chads.localvpn.core.concurrency.WorkerShutdownManager;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.data.NetworkLimits;
import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

public final class DnsRequestScheduler implements AsyncResourceCleanup {

    private final ThreadPoolExecutor dnsWorkers;
    private final SessionResourceRegistry workerResources = new SessionResourceRegistry();
    private final int arrivalBudgetMilliseconds;

    public DnsRequestScheduler() throws IOException {

        this(NetworkLimits.DNS_WORKERS, NetworkLimits.DNS_QUEUE_CAPACITY, NetworkLimits.DNS_QUERY_TIMEOUT_MS);
    }

    public DnsRequestScheduler(int workerCount, int queueCapacity, int arrivalBudgetMilliseconds) throws IOException {

        if (workerCount <= 0 || queueCapacity <= 0 || arrivalBudgetMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive DNS scheduling limits required");
        }

        this.arrivalBudgetMilliseconds = arrivalBudgetMilliseconds;
        dnsWorkers = new ThreadPoolExecutor(workerCount, workerCount, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(queueCapacity));
        workerResources.registerOwnedSessionResource(() -> WorkerShutdownManager.shutdownAndAwaitWorkerExecutorTermination(
            dnsWorkers, NetworkLimits.WORKER_STOP_TIMEOUT_MS));
    }

    public void submitDnsRequest(IntConsumer processWithinRemainingBudget, Runnable rejectExpiredOrOverloadedRequest) {

        long arrivalDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(arrivalBudgetMilliseconds);

        try {
            dnsWorkers.execute(() -> {
                long remainingNanoseconds = arrivalDeadline - System.nanoTime();

                if (remainingNanoseconds <= 0 || dnsWorkers.isShutdown()) {
                    rejectExpiredOrOverloadedRequest.run();
                    return;
                }

                int remainingMilliseconds = (int) (1 + (remainingNanoseconds - 1) / TimeUnit.MILLISECONDS.toNanos(1));
                processWithinRemainingBudget.accept(remainingMilliseconds);
            });
        } catch (RejectedExecutionException unavailableWorkers) {
            rejectExpiredOrOverloadedRequest.run();
        }
    }

    @Override
    public CompletableFuture<Void> requestResourceCleanup() {

        dnsWorkers.shutdownNow();
        return workerResources.requestResourceCleanup();
    }

    @Override
    public void close() throws IOException {

        requestResourceCleanup();
        workerResources.close();
    }
}
