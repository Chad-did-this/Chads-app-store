package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class VpnSessionLifecycleManager {
    private static final AtomicLong SERVICE_OWNER_ID_SEQUENCE = new AtomicLong();
    private static final AtomicReference<VpnSessionLifecycleManager> CURRENT_VPN_RESOURCE_OWNER = new AtomicReference<>();
    private final long ownerId = SERVICE_OWNER_ID_SEQUENCE.incrementAndGet();
    private final Executor sessionLifecycleWorker;
    private final Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver;
    private final AtomicBoolean healthCheckQueued = new AtomicBoolean();
    private long revision;
    private long generation;
    private VpnSessionCancellationToken sessionCancellationToken;
    private ManagedVpnSession managedVpnSession;
    private boolean serviceDestroyed;
    private boolean sessionFailed;
    private boolean sessionCleanupFailed;
    private String sessionStopReason = "Stopped";
    private VpnLifecycleStatusSnapshot snapshot;

    public VpnSessionLifecycleManager(Executor sessionLifecycleWorker, Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver) {
        this.sessionLifecycleWorker = sessionLifecycleWorker;
        this.lifecycleStatusObserver = lifecycleStatusObserver;
        snapshot = createAndStoreLifecycleStatus(VpnLifecycleState.STOPPED, "Stopped", true);
        notifyLifecycleStatusObserver(snapshot);
    }

    public static boolean areVpnResourcesAvailable() {

        return CURRENT_VPN_RESOURCE_OWNER.get() == null;
    }

    public synchronized VpnLifecycleStatusSnapshot getCurrentLifecycleStatus() {

        return snapshot;
    }

    private VpnLifecycleStatusSnapshot createAndStoreLifecycleStatus(VpnLifecycleState state, String reason, boolean released) {
        snapshot = new VpnLifecycleStatusSnapshot(ownerId, generation,
            ++revision, state, reason, released);
        return snapshot;
    }

    private void notifyLifecycleStatusObserver(VpnLifecycleStatusSnapshot nextStatus) {
        try {

            lifecycleStatusObserver.accept(nextStatus);

        } catch (RuntimeException ignoredObserver) {
        }
    }

    public boolean requestVpnSessionStart(String sessionDisplayLabel, ManagedVpnSession.Factory sessionFactory) {
        VpnSessionCancellationToken requestedSessionToken;
        VpnLifecycleStatusSnapshot nextStatus;
        synchronized (this) {
            if (!canAcceptNewSessionStart()) {
                return false;
            }

            requestedSessionToken = prepareNewSessionState();

            nextStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STARTING, "Starting " + sessionDisplayLabel, false);
        }
        notifyLifecycleStatusObserver(nextStatus);
        sessionLifecycleWorker.execute(() -> startSessionWithExclusiveResourceOwnership(requestedSessionToken, sessionFactory));
        return true;
    }

    private boolean canAcceptNewSessionStart() {

        return !serviceDestroyed && snapshot.canStartFromLifecycleSnapshot() && areVpnResourcesAvailable();
    }

    private VpnSessionCancellationToken prepareNewSessionState() {

        VpnSessionCancellationToken newSessionToken = new VpnSessionCancellationToken();

        sessionCancellationToken = newSessionToken;
        generation = newSessionToken.sessionGenerationId;
        sessionFailed = false;
        sessionCleanupFailed = false;
        sessionStopReason = "Stopped";

        return newSessionToken;
    }

    private void startSessionWithExclusiveResourceOwnership(VpnSessionCancellationToken requestedSessionToken,
            ManagedVpnSession.Factory sessionFactory) {
        if (!requestedSessionToken.isActive()) {
            return;
        }
        if (!CURRENT_VPN_RESOURCE_OWNER.compareAndSet(null, this)) {
            reportSessionFailureAndRequestShutdown(requestedSessionToken, "Previous session cleanup incomplete");
            return;
        }
        try {
            ManagedVpnSession createdVpnSession = sessionFactory.createSession(requestedSessionToken);
            synchronized (this) {

                managedVpnSession = createdVpnSession;
            }
            if (requestedSessionToken.isActive()) {
                createdVpnSession.startSessionEngine();
            }
            publishRunningStatusIfSessionStillActive(requestedSessionToken, createdVpnSession);
        } catch (Exception | LinkageError startupFailure) {
            if (requestedSessionToken.isActive()) {

                reportSessionFailureAndRequestShutdown(requestedSessionToken,
                    "Startup failed: " + startupFailure.getClass().getSimpleName());
            }
        }
    }

    private void publishRunningStatusIfSessionStillActive(VpnSessionCancellationToken requestedSessionToken,
            ManagedVpnSession createdVpnSession) {

        VpnLifecycleStatusSnapshot runningStatus;

        synchronized (this) {

            if (sessionCancellationToken != requestedSessionToken || !requestedSessionToken.isActive()) {
                return;
            }

            runningStatus = createAndStoreLifecycleStatus(VpnLifecycleState.RUNNING_UNVERIFIED,
                createdVpnSession.getSessionDisplayName() + " running — connectivity unverified", false);
        }

        notifyLifecycleStatusObserver(runningStatus);
    }

    public void requestVpnSessionStop(String reason) {

        requestSessionShutdown(null, reason, false);
    }

    public void reportSessionFailureAndRequestShutdown(VpnSessionCancellationToken expectedSessionToken, String reason) {

        requestSessionShutdown(expectedSessionToken, reason, true);
    }

    private void requestSessionShutdown(VpnSessionCancellationToken expectedSessionToken, String reason, boolean failure) {
        VpnSessionCancellationToken closingSessionToken;
        VpnLifecycleStatusSnapshot nextStatus;
        synchronized (this) {
            if (expectedSessionToken != null && sessionCancellationToken != expectedSessionToken) {
                return;
            }
            closingSessionToken = sessionCancellationToken;
            if (closingSessionToken == null) {
                nextStatus = createAndStoreLifecycleStatus(sessionFailed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED,
                    sessionFailed ? sessionStopReason : reason, true);
            } else {
                if (snapshot.lifecycleState == VpnLifecycleState.STOPPING) {
                    return;
                }
                closingSessionToken.cancel();
                sessionFailed |= failure;
                if (!sessionFailed || failure) {
                    sessionStopReason = reason;
                }
                nextStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STOPPING, "Stopping: " + sessionStopReason, false);
            }
        }
        notifyLifecycleStatusObserver(nextStatus);
        if (closingSessionToken != null) {

            sessionLifecycleWorker.execute(() -> closeSessionAndReleaseResourceOwnership(closingSessionToken));
        }
    }

    private void closeSessionAndReleaseResourceOwnership(VpnSessionCancellationToken closingSessionToken) {
        ManagedVpnSession ownedVpnSession;
        synchronized (this) {
            if (sessionCancellationToken != closingSessionToken) {
                return;
            }
            closingSessionToken.cancel();
            ownedVpnSession = managedVpnSession;
        }
        try {
            if (ownedVpnSession != null) {
                ownedVpnSession.close();
            }
        } catch (Exception | LinkageError cleanupFailure) {
            recordIncompleteSessionCleanup(cleanupFailure);

            return;
        }
        releaseResourcesAndPublishTerminalStatus(closingSessionToken);
    }

    private void recordIncompleteSessionCleanup(Throwable cleanupFailure) {

        VpnLifecycleStatusSnapshot failedStatus;

        synchronized (this) {

            sessionFailed = true;
            sessionCleanupFailed = true;
            sessionStopReason = "Cleanup incomplete: " + cleanupFailure.getClass().getSimpleName();

            failedStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED, sessionStopReason, false);
        }

        notifyLifecycleStatusObserver(failedStatus);
    }

    private void releaseResourcesAndPublishTerminalStatus(VpnSessionCancellationToken closingSessionToken) {

        VpnLifecycleStatusSnapshot nextStatus;

        synchronized (this) {

            if (sessionCancellationToken != closingSessionToken) {
                return;
            }
            managedVpnSession = null;
            CURRENT_VPN_RESOURCE_OWNER.compareAndSet(this, null);
            sessionCancellationToken = null;
            if (sessionCleanupFailed) {
                sessionStopReason = "Cleanup recovered; previous failure recorded";
            }
            nextStatus = createAndStoreLifecycleStatus(sessionFailed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED, sessionStopReason, true);
        }
        notifyLifecycleStatusObserver(nextStatus);
    }

    public void scheduleSessionHealthCheck() {
        VpnSessionCancellationToken expectedSessionToken;
        synchronized (this) {
            if (snapshot.lifecycleState != VpnLifecycleState.RUNNING_UNVERIFIED || sessionCancellationToken == null) {
                return;
            }
            expectedSessionToken = sessionCancellationToken;
        }
        if (!healthCheckQueued.compareAndSet(false, true)) {
            return;
        }
        sessionLifecycleWorker.execute(() -> checkSessionHealthAndUpdateStatistics(expectedSessionToken));
    }

    private void checkSessionHealthAndUpdateStatistics(VpnSessionCancellationToken expectedSessionToken) {

        try {

            ManagedVpnSession ownedVpnSession = findActiveSessionForHealthCheck(expectedSessionToken);

            if (ownedVpnSession == null) {
                return;
            }

            if (!ownedVpnSession.isSessionEngineHealthy()) {

                reportSessionFailureAndRequestShutdown(expectedSessionToken, "Session engine stopped");

            } else {

                ownedVpnSession.updateSessionTrafficStatistics();
            }

        } catch (RuntimeException | LinkageError healthFailure) {

            reportSessionFailureAndRequestShutdown(expectedSessionToken,
                "Health check failed: " + healthFailure.getClass().getSimpleName());

        } finally {

            healthCheckQueued.set(false);
        }
    }

    private synchronized ManagedVpnSession findActiveSessionForHealthCheck(VpnSessionCancellationToken expectedSessionToken) {

        return sessionCancellationToken == expectedSessionToken && expectedSessionToken.isActive()
            ? managedVpnSession : null;
    }

    public void handleServiceDestruction() {
        synchronized (this) {
            serviceDestroyed = true;
            if (sessionCancellationToken == null) {
                return;
            }
        }
        requestVpnSessionStop("Service destroyed");
    }
}
