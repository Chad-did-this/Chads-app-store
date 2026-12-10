package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class VpnSessionLifecycleManager {

    private static final AtomicLong SERVICE_OWNER_ID_SEQUENCE = new AtomicLong();
    private static final AtomicReference<VpnSessionLifecycleManager> CURRENT_VPN_RESOURCE_OWNER = new AtomicReference<>();
    private final long serviceOwnerId = SERVICE_OWNER_ID_SEQUENCE.incrementAndGet();
    private final Executor sessionLifecycleWorker;
    private final Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver;
    private final AtomicBoolean isHealthCheckQueued = new AtomicBoolean();
    private long lifecycleStatusRevision;
    private long sessionGenerationId;
    private VpnSessionCancellationToken sessionCancellationToken;
    private ManagedVpnSession managedVpnSession;
    private boolean serviceDestroyed;
    private boolean sessionFailed;
    private boolean sessionCleanupFailed;
    private String sessionStopReason = "Stopped";
    private VpnLifecycleStatusSnapshot currentLifecycleStatus;

    public VpnSessionLifecycleManager(Executor sessionLifecycleWorker, Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver) {

        this.sessionLifecycleWorker = sessionLifecycleWorker;
        this.lifecycleStatusObserver = lifecycleStatusObserver;
        currentLifecycleStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STOPPED, "Stopped", true);
        notifyLifecycleStatusObserver(currentLifecycleStatus);
    }

    public static boolean areVpnResourcesAvailable() {

        return CURRENT_VPN_RESOURCE_OWNER.get() == null;
    }

    public synchronized VpnLifecycleStatusSnapshot getCurrentLifecycleStatus() {

        return currentLifecycleStatus;
    }

    private VpnLifecycleStatusSnapshot createAndStoreLifecycleStatus(VpnLifecycleState newLifecycleState,
            String statusMessage, boolean areSessionResourcesReleased) {
        currentLifecycleStatus = new VpnLifecycleStatusSnapshot(serviceOwnerId, sessionGenerationId,
            ++lifecycleStatusRevision, newLifecycleState, statusMessage, areSessionResourcesReleased);
        return currentLifecycleStatus;
    }

    private void notifyLifecycleStatusObserver(VpnLifecycleStatusSnapshot nextLifecycleStatus) {

        try {

            lifecycleStatusObserver.accept(nextLifecycleStatus);

        } catch (RuntimeException ignoredObserver) {
        }
    }

    public boolean requestVpnSessionStart(String sessionDisplayLabel, ManagedVpnSession.Factory sessionFactory) {

        VpnSessionCancellationToken requestedSessionToken;
        VpnLifecycleStatusSnapshot nextLifecycleStatus;
        synchronized (this) {
            if (!canAcceptNewSessionStart()) {
                return false;
            }

            requestedSessionToken = prepareNewSessionState();

            nextLifecycleStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STARTING, "Starting " + sessionDisplayLabel, false);
        }
        notifyLifecycleStatusObserver(nextLifecycleStatus);
        sessionLifecycleWorker.execute(() -> startSessionWithExclusiveResourceOwnership(requestedSessionToken, sessionFactory));
        return true;
    }

    private boolean canAcceptNewSessionStart() {

        return !serviceDestroyed && currentLifecycleStatus.canStartFromLifecycleSnapshot() && areVpnResourcesAvailable();
    }

    private VpnSessionCancellationToken prepareNewSessionState() {

        VpnSessionCancellationToken newSessionToken = new VpnSessionCancellationToken();

        sessionCancellationToken = newSessionToken;
        sessionGenerationId = newSessionToken.sessionGenerationId;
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

    public void requestVpnSessionStop(String shutdownReason) {

        requestSessionShutdown(null, shutdownReason, false);
    }

    public void reportSessionFailureAndRequestShutdown(VpnSessionCancellationToken expectedSessionToken, String shutdownReason) {

        requestSessionShutdown(expectedSessionToken, shutdownReason, true);
    }

    private void requestSessionShutdown(VpnSessionCancellationToken expectedSessionToken, String shutdownReason, boolean isFailureTriggeredShutdown) {

        VpnSessionCancellationToken closingSessionToken;
        VpnLifecycleStatusSnapshot nextLifecycleStatus;
        synchronized (this) {
            if (expectedSessionToken != null && sessionCancellationToken != expectedSessionToken) {
                return;
            }
            closingSessionToken = sessionCancellationToken;
            if (closingSessionToken == null) {
                nextLifecycleStatus = createAndStoreLifecycleStatus(sessionFailed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED,
                    sessionFailed ? sessionStopReason : shutdownReason, true);
            } else {
                if (currentLifecycleStatus.lifecycleState == VpnLifecycleState.STOPPING) {
                    return;
                }
                closingSessionToken.cancel();
                sessionFailed |= isFailureTriggeredShutdown;
                if (!sessionFailed || isFailureTriggeredShutdown) {
                    sessionStopReason = shutdownReason;
                }
                nextLifecycleStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STOPPING, "Stopping: " + sessionStopReason, false);
            }
        }
        notifyLifecycleStatusObserver(nextLifecycleStatus);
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

        VpnLifecycleStatusSnapshot nextLifecycleStatus;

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
            nextLifecycleStatus = createAndStoreLifecycleStatus(sessionFailed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED, sessionStopReason, true);
        }
        notifyLifecycleStatusObserver(nextLifecycleStatus);
    }

    public void scheduleSessionHealthCheck() {

        VpnSessionCancellationToken expectedSessionToken;
        synchronized (this) {
            if (currentLifecycleStatus.lifecycleState != VpnLifecycleState.RUNNING_UNVERIFIED || sessionCancellationToken == null) {
                return;
            }
            expectedSessionToken = sessionCancellationToken;
        }
        if (!isHealthCheckQueued.compareAndSet(false, true)) {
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

            isHealthCheckQueued.set(false);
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
