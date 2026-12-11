package com.chads.localvpn.vpn.lifecycle;

import com.chads.localvpn.data.NetworkLimits;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class VpnLifecycleOperationWatchdog {

    public interface DeadlineScheduler {

        Runnable scheduleDeadline(Runnable deadlineCallback, long timeoutMilliseconds);
    }

    public static final class OperationObservation {

        public final String operationName;
        private Runnable cancelDeadline;

        private OperationObservation(String operationName) {

            this.operationName = operationName;
        }

        public void stopObservingOperation() {

            cancelDeadline.run();
        }
    }

    private static final ScheduledThreadPoolExecutor DEADLINE_WORKER = createDeadlineWorker();
    private final DeadlineScheduler deadlineScheduler;
    private final long operationTimeoutMilliseconds;

    public VpnLifecycleOperationWatchdog() {

        this((callback, timeout) -> {
            ScheduledFuture<?> pendingDeadline = DEADLINE_WORKER.schedule(callback, timeout, TimeUnit.MILLISECONDS);
            return () -> pendingDeadline.cancel(false);
        }, NetworkLimits.LIFECYCLE_OPERATION_TIMEOUT_MS);
    }

    public VpnLifecycleOperationWatchdog(DeadlineScheduler deadlineScheduler, long operationTimeoutMilliseconds) {

        if (operationTimeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive lifecycle observation timeout required");
        }

        this.deadlineScheduler = deadlineScheduler;
        this.operationTimeoutMilliseconds = operationTimeoutMilliseconds;
    }

    private static ScheduledThreadPoolExecutor createDeadlineWorker() {

        ScheduledThreadPoolExecutor deadlineWorker = new ScheduledThreadPoolExecutor(1, operation -> {
            Thread workerThread = new Thread(operation, "vpn-lifecycle-deadline");
            workerThread.setDaemon(true);
            return workerThread;
        });

        deadlineWorker.setRemoveOnCancelPolicy(true);

        return deadlineWorker;
    }

    public OperationObservation observeOperation(String operationName, Consumer<OperationObservation> onDeadlineReached) {

        OperationObservation observation = new OperationObservation(operationName);

        observation.cancelDeadline = deadlineScheduler.scheduleDeadline(
            () -> onDeadlineReached.accept(observation), operationTimeoutMilliseconds);

        return observation;
    }
}
