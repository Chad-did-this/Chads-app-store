package com.chads.localvpn.vpn;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import com.chads.localvpn.core.resources.AsyncResourceCleanup;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class NativePacketEngineOwner {

    public interface NativeEngineOperations {

        boolean startEngine(String configurationPath, int interfaceDescriptor);

        boolean stopEngineAndJoinThread();

        boolean isEngineRunning();
    }

    private final NativeEngineOperations nativeEngine;
    private final long terminationWaitMilliseconds;
    private boolean nativeThreadMayOwnInterface;
    private boolean nativeStartupUnconfirmed;
    private FutureTask<Boolean> nativeTermination;

    public NativePacketEngineOwner(NativeEngineOperations nativeEngine, long terminationWaitMilliseconds) {

        if (terminationWaitMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive native termination wait required");
        }

        this.nativeEngine = nativeEngine;
        this.terminationWaitMilliseconds = terminationWaitMilliseconds;
    }

    public void startPacketEngine(String configurationPath, int interfaceDescriptor) throws IOException {

        if (nativeThreadMayOwnInterface || nativeTermination != null || nativeStartupUnconfirmed) {
            throw new IOException("Native owner cannot be reused");
        }

        nativeThreadMayOwnInterface = true;

        try {
            nativeThreadMayOwnInterface = nativeEngine.startEngine(configurationPath, interfaceDescriptor);
        } catch (RuntimeException | LinkageError uncertainStartup) {
            nativeStartupUnconfirmed = true;
            throw uncertainStartup;
        }

        if (!nativeThreadMayOwnInterface) {
            throw new IOException("Packet engine did not start");
        }
    }

    public boolean isPacketEngineRunning() {

        return nativeThreadMayOwnInterface && nativeTermination == null && nativeEngine.isEngineRunning();
    }

    public CompletableFuture<Void> requestCleanupAfterConfirmedTermination(AsyncResourceCleanup dependentResources) throws IOException {

        confirmTerminationBeforeInterfaceRelease();

        return dependentResources.requestResourceCleanup();
    }

    public void confirmTerminationBeforeInterfaceRelease() throws IOException {

        if (nativeStartupUnconfirmed) {
            throw new IOException("Native startup outcome unknown; TUN retained");
        }

        if (!nativeThreadMayOwnInterface) {
            return;
        }

        if (nativeTermination == null) {
            FutureTask<Boolean> terminationAttempt = new FutureTask<>(nativeEngine::stopEngineAndJoinThread);
            Thread terminationWorker = new Thread(terminationAttempt, "local-vpn-native-stop");
            terminationWorker.setDaemon(true);
            terminationWorker.start();
            nativeTermination = terminationAttempt;
        }

        try {
            if (!nativeTermination.get(terminationWaitMilliseconds, TimeUnit.MILLISECONDS)) {
                throw new IOException("Native join failed; safe retry unsupported; TUN retained");
            }
            nativeThreadMayOwnInterface = false;
        } catch (TimeoutException deadlineReached) {
            throw new IOException("Native termination pending; TUN retained", deadlineReached);
        } catch (InterruptedException interruptedWait) {
            Thread.currentThread().interrupt();
            throw new IOException("Native termination wait interrupted; TUN retained", interruptedWait);
        } catch (ExecutionException nativeStopFailure) {
            throw new IOException("Native termination outcome unknown; TUN retained", nativeStopFailure.getCause());
        }
    }
}
