package com.chads.localvpn.vpn.lifecycle;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.data.VpnActivityLog;
import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class VpnSessionNetworkCancellation {

    private static final ThreadPoolExecutor CANCELLATION_WORKER = new ThreadPoolExecutor(
        1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1), operation -> {
            Thread workerThread = new Thread(operation, "vpn-network-cancellation");
            workerThread.setDaemon(true);
            return workerThread;
        });

    private final FutureTask<Void> networkCancellation;

    public VpnSessionNetworkCancellation(ManagedVpnSession session) {

        networkCancellation = new FutureTask<>(() -> {
            session.cancelSessionNetworkOperations();
            return null;
        });
    }

    public void requestNetworkCancellation() {

        CANCELLATION_WORKER.execute(networkCancellation);
    }

    public void confirmCancellationWorkerFinished() throws IOException {

        try {
            networkCancellation.get(NetworkLimits.WORKER_STOP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException cancellationPending) {
            throw new IOException("Network cancellation still pending; ownership retained", cancellationPending);
        } catch (InterruptedException interruptedWait) {
            Thread.currentThread().interrupt();
            throw new IOException("Network cancellation wait interrupted; ownership retained", interruptedWait);
        } catch (ExecutionException cancellationFailure) {
            VpnActivityLog.recordActivityLogEvent("ERROR",
                "Network cancellation failed: " + cancellationFailure.getCause().getClass().getSimpleName()
                    + "; session cleanup must confirm release");
        }
    }
}
