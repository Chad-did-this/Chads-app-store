package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleOperationWatchdog.OperationObservation;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class VpnSessionLifecycleManager {

    private static final AtomicLong SERVICE_OWNER_ID_SEQUENCE = new AtomicLong();
    private static final AtomicReference<VpnSessionLifecycleManager> CURRENT_VPN_RESOURCE_OWNER = new AtomicReference<>();
    private final long serviceOwnerId = SERVICE_OWNER_ID_SEQUENCE.incrementAndGet();
    private final Executor sessionLifecycleWorker;
    private final VpnLifecycleOperationWatchdog operationWatchdog;
    private OperationObservation currentOperationObservation;
    private boolean sessionCleanupQueued;
    private Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver;
    private long serviceAttachmentId;
    private final AtomicReference<VpnSessionCancellationToken> queuedHealthCheckToken = new AtomicReference<>();
    private long lifecycleStatusRevision;
    private long sessionGenerationId;
    private VpnSessionCancellationToken sessionCancellationToken;
    private ManagedVpnSession managedVpnSession;
    private VpnSessionNetworkCancellation sessionNetworkCancellation;
    private boolean serviceDestroyed;
    private boolean sessionFailed;
    private boolean sessionCleanupFailed;
    private String sessionStopReason = "Stopped";
    private VpnLifecycleStatusSnapshot currentLifecycleStatus;

    public VpnSessionLifecycleManager(Executor sessionLifecycleWorker, Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver) {

        this(sessionLifecycleWorker, lifecycleStatusObserver, new VpnLifecycleOperationWatchdog());
    }

    public VpnSessionLifecycleManager(Executor sessionLifecycleWorker,
            Consumer<VpnLifecycleStatusSnapshot> lifecycleStatusObserver, VpnLifecycleOperationWatchdog operationWatchdog) {

        this.sessionLifecycleWorker = sessionLifecycleWorker;
        this.operationWatchdog = operationWatchdog;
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

        Consumer<VpnLifecycleStatusSnapshot> attachedObserver;

        synchronized (this) {
            if (currentLifecycleStatus != nextLifecycleStatus) {
                return;
            }
            attachedObserver = lifecycleStatusObserver;
        }

        VpnRuntimeStatus.publishRuntimeStatusIfNewer(nextLifecycleStatus);

        try {

            if (attachedObserver != null) {
                attachedObserver.accept(nextLifecycleStatus);
            }

        } catch (RuntimeException observerFailure) {
            VpnActivityLog.recordActivityLogEvent("ERROR",
                "Lifecycle observer failed: " + observerFailure.getClass().getSimpleName());
        }
    }

    public boolean requestVpnSessionStart(String sessionDisplayLabel, ManagedVpnSession.Factory sessionFactory) {

        VpnSessionCancellationToken requestedSessionToken;
        VpnLifecycleStatusSnapshot nextLifecycleStatus;
        synchronized (this) {
            if (!canAcceptNewSessionStart()) {
                return false;
            }

            if (!CURRENT_VPN_RESOURCE_OWNER.compareAndSet(null, this)) {
                return false;
            }

            requestedSessionToken = prepareNewSessionState();

            nextLifecycleStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STARTING, "Starting " + sessionDisplayLabel, false);
        }
        notifyLifecycleStatusObserver(nextLifecycleStatus);
        try {
            OperationObservation startupObservation = observeLifecycleOperation(requestedSessionToken, "Startup");
            sessionLifecycleWorker.execute(() -> {
                try {
                    startSessionWithExclusiveResourceOwnership(requestedSessionToken, sessionFactory);
                } finally {
                    finishObservingLifecycleOperation(startupObservation);
                }
            });
            return true;
        } catch (RejectedExecutionException schedulingFailure) {
            rejectUnscheduledSessionStart(requestedSessionToken);
            return false;
        }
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
        queuedHealthCheckToken.set(null);

        return newSessionToken;
    }

    private void startSessionWithExclusiveResourceOwnership(VpnSessionCancellationToken requestedSessionToken,
            ManagedVpnSession.Factory sessionFactory) {
        synchronized (this) {
            if (sessionCancellationToken != requestedSessionToken || !requestedSessionToken.isActive()) {
                return;
            }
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

    private void requestSessionShutdown(VpnSessionCancellationToken expectedSessionToken, String shutdownReason,
        boolean isFailureTriggeredShutdown) {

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
                if (sessionCleanupQueued) {
                    return;
                }
                closingSessionToken.cancel();
                finishObservingLifecycleOperation(currentOperationObservation);
                sessionCleanupQueued = true;
                sessionFailed |= isFailureTriggeredShutdown;
                if (!sessionFailed || isFailureTriggeredShutdown) {
                    sessionStopReason = shutdownReason;
                }
                nextLifecycleStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STOPPING, "Stopping: " + sessionStopReason, false);
            }
        }
        if (closingSessionToken != null) {
            requestIndependentNetworkCancellation(closingSessionToken);
        }

        notifyLifecycleStatusObserver(nextLifecycleStatus);
        if (closingSessionToken != null) {

            try {
                observeLifecycleOperation(closingSessionToken, "Cleanup");
                sessionLifecycleWorker.execute(() -> closeSessionAndReleaseResourceOwnership(closingSessionToken));
            } catch (RejectedExecutionException schedulingFailure) {
                recordIncompleteSessionCleanup(closingSessionToken, schedulingFailure);
                finishSessionCleanupAttempt(closingSessionToken);
            }
        }
    }

    private void requestIndependentNetworkCancellation(VpnSessionCancellationToken expectedSessionToken) {

        VpnSessionNetworkCancellation cancellationRequest;

        synchronized (this) {

            if (sessionCancellationToken != expectedSessionToken || managedVpnSession == null
                    || sessionNetworkCancellation != null) {
                return;
            }

            cancellationRequest = new VpnSessionNetworkCancellation(managedVpnSession);
            sessionNetworkCancellation = cancellationRequest;
        }

        try {
            cancellationRequest.requestNetworkCancellation();
        } catch (RejectedExecutionException schedulingFailure) {
            synchronized (this) {
                if (sessionNetworkCancellation == cancellationRequest) {
                    sessionNetworkCancellation = null;
                }
            }

            VpnActivityLog.recordActivityLogEvent("ERROR", "Independent network cancellation scheduling rejected");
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

            if (sessionNetworkCancellation != null) {
                sessionNetworkCancellation.confirmCancellationWorkerFinished();
            }
        } catch (Exception | LinkageError cleanupFailure) {
            recordIncompleteSessionCleanup(closingSessionToken, cleanupFailure);
            finishSessionCleanupAttempt(closingSessionToken);

            return;
        }
        releaseResourcesAndPublishTerminalStatus(closingSessionToken);
    }

    private void recordIncompleteSessionCleanup(VpnSessionCancellationToken closingSessionToken, Throwable cleanupFailure) {

        VpnLifecycleStatusSnapshot failedStatus;

        synchronized (this) {

            if (sessionCancellationToken != closingSessionToken) {
                return;
            }
            sessionFailed = true;
            sessionCleanupFailed = true;
            String cleanupDetails = "Cleanup incomplete: " + cleanupFailure.getClass().getSimpleName();

            failedStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED,
                sessionStopReason + "; " + cleanupDetails, false);
        }

        notifyLifecycleStatusObserver(failedStatus);
    }

    private void releaseResourcesAndPublishTerminalStatus(VpnSessionCancellationToken closingSessionToken) {

        VpnLifecycleStatusSnapshot nextLifecycleStatus;

        synchronized (this) {

            if (sessionCancellationToken != closingSessionToken) {
                return;
            }
            finishSessionCleanupAttempt(closingSessionToken);
            managedVpnSession = null;
            sessionNetworkCancellation = null;
            CURRENT_VPN_RESOURCE_OWNER.compareAndSet(this, null);
            sessionCancellationToken = null;
            String terminalMessage = sessionCleanupFailed
                ? sessionStopReason + "; cleanup recovered" : sessionStopReason;
            sessionStopReason = terminalMessage;
            nextLifecycleStatus = createAndStoreLifecycleStatus(sessionFailed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED,
                terminalMessage, true);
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
        if (!queuedHealthCheckToken.compareAndSet(null, expectedSessionToken)) {
            return;
        }
        try {
            OperationObservation healthObservation = observeLifecycleOperation(expectedSessionToken, "Health check");
            sessionLifecycleWorker.execute(() -> {
                try {
                    checkSessionHealthAndUpdateStatistics(expectedSessionToken);
                } finally {
                    finishObservingLifecycleOperation(healthObservation);
                }
            });
        } catch (RejectedExecutionException schedulingFailure) {
            queuedHealthCheckToken.compareAndSet(expectedSessionToken, null);
            reportSessionFailureAndRequestShutdown(expectedSessionToken, "Health check scheduling rejected");
        }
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

            queuedHealthCheckToken.compareAndSet(expectedSessionToken, null);
        }
    }

    private synchronized ManagedVpnSession findActiveSessionForHealthCheck(VpnSessionCancellationToken expectedSessionToken) {

        return sessionCancellationToken == expectedSessionToken && expectedSessionToken.isActive()
            ? managedVpnSession : null;
    }

    private synchronized OperationObservation observeLifecycleOperation(VpnSessionCancellationToken expectedSessionToken,
            String operationName) {

        if (sessionCancellationToken != expectedSessionToken
                || (!expectedSessionToken.isActive() && !operationName.equals("Cleanup"))) {
            return null;
        }

        finishObservingLifecycleOperation(currentOperationObservation);

        currentOperationObservation = operationWatchdog.observeOperation(operationName,
            observation -> handleOverdueLifecycleOperation(expectedSessionToken, observation));

        return currentOperationObservation;
    }

    private synchronized void finishObservingLifecycleOperation(OperationObservation completedObservation) {

        if (completedObservation == null || currentOperationObservation != completedObservation) {
            return;
        }

        completedObservation.stopObservingOperation();
        currentOperationObservation = null;
    }

    private synchronized void finishSessionCleanupAttempt(VpnSessionCancellationToken expectedSessionToken) {

        if (sessionCancellationToken != expectedSessionToken) {
            return;
        }

        sessionCleanupQueued = false;
        finishObservingLifecycleOperation(currentOperationObservation);
    }

    private void handleOverdueLifecycleOperation(VpnSessionCancellationToken expectedSessionToken,
            OperationObservation overdueObservation) {

        VpnLifecycleStatusSnapshot overdueStatus = null;

        synchronized (this) {

            if (sessionCancellationToken != expectedSessionToken || currentOperationObservation != overdueObservation) {
                return;
            }

            expectedSessionToken.cancel();
            finishObservingLifecycleOperation(overdueObservation);

            if (sessionCleanupQueued) {
                sessionFailed = true;
                sessionCleanupFailed = true;
                overdueStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED,
                    sessionStopReason + "; Cleanup deadline exceeded; resources retained", false);
            }
        }

        if (overdueStatus != null) {
            notifyLifecycleStatusObserver(overdueStatus);
        } else {
            reportSessionFailureAndRequestShutdown(expectedSessionToken,
                overdueObservation.operationName + " deadline exceeded; cancellation requested");
        }
    }

    public void rejectVpnStartRequest(String rejectionReason) {

        VpnLifecycleStatusSnapshot rejectedStatus;

        synchronized (this) {
            if (!canAcceptNewSessionStart()) {
                return;
            }
            sessionFailed = true;
            sessionStopReason = rejectionReason;
            rejectedStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED, rejectionReason, true);
        }

        notifyLifecycleStatusObserver(rejectedStatus);
    }

    private void rejectUnscheduledSessionStart(VpnSessionCancellationToken rejectedSessionToken) {

        VpnLifecycleStatusSnapshot rejectedStatus;

        synchronized (this) {
            if (sessionCancellationToken != rejectedSessionToken) {
                return;
            }
            rejectedSessionToken.cancel();
            finishObservingLifecycleOperation(currentOperationObservation);
            sessionCancellationToken = null;
            CURRENT_VPN_RESOURCE_OWNER.compareAndSet(this, null);
            sessionFailed = true;
            sessionStopReason = "Startup scheduling rejected";
            rejectedStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED, sessionStopReason, true);
        }

        notifyLifecycleStatusObserver(rejectedStatus);
    }

    public long attachServiceObserver(Consumer<VpnLifecycleStatusSnapshot> statusObserver) {

        VpnSessionCancellationToken previousSessionToken;
        long attachmentId;

        synchronized (this) {
            lifecycleStatusObserver = statusObserver;
            serviceDestroyed = false;
            attachmentId = ++serviceAttachmentId;
            previousSessionToken = sessionCancellationToken;
        }

        if (previousSessionToken != null) {
            requestSessionShutdown(previousSessionToken, "Service replaced; cleaning previous session", false);
        }

        return attachmentId;
    }

    public synchronized boolean isServiceObserverAttached(long attachmentId) {

        return serviceAttachmentId == attachmentId && lifecycleStatusObserver != null;
    }

    public void detachServiceObserver(long attachmentId) {

        VpnSessionCancellationToken detachedSessionToken;

        synchronized (this) {
            if (!isServiceObserverAttached(attachmentId)) {
                return;
            }
            lifecycleStatusObserver = null;
            detachedSessionToken = sessionCancellationToken;
        }

        if (detachedSessionToken != null) {
            requestSessionShutdown(detachedSessionToken, "Service destroyed", false);
        }
    }

    public static boolean canPublishResourceOwnerStatus(VpnLifecycleStatusSnapshot lifecycleStatus) {

        VpnSessionLifecycleManager resourceOwner = CURRENT_VPN_RESOURCE_OWNER.get();

        return resourceOwner == null || resourceOwner.serviceOwnerId == lifecycleStatus.serviceOwnerId;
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
