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

    public boolean requestVpnSessionStart(String label, ManagedVpnSession.Factory factory) {
        VpnSessionCancellationToken requestedSessionToken;
        VpnLifecycleStatusSnapshot nextStatus;
        synchronized (this) {
            if (serviceDestroyed || !snapshot.canStart() || !areVpnResourcesAvailable()) {
                return false;
            }
            requestedSessionToken = new VpnSessionCancellationToken();
            sessionCancellationToken = requestedSessionToken;
            generation = requestedSessionToken.id;
            sessionFailed = false;
            sessionCleanupFailed = false;
            sessionStopReason = "Stopped";
            nextStatus = createAndStoreLifecycleStatus(VpnLifecycleState.STARTING, "Starting " + label, false);
        }
        notifyLifecycleStatusObserver(nextStatus);
        sessionLifecycleWorker.execute(() -> startSessionWithExclusiveResourceOwnership(requestedSessionToken, label, factory));
        return true;
    }

    private void startSessionWithExclusiveResourceOwnership(VpnSessionCancellationToken requestedSessionToken, String label, ManagedVpnSession.Factory factory) {
        if (!requestedSessionToken.isActive()) {
            return;
        }
        if (!CURRENT_VPN_RESOURCE_OWNER.compareAndSet(null, this)) {
            reportSessionFailureAndRequestShutdown(requestedSessionToken, "Previous session cleanup incomplete");
            return;
        }
        try {
            ManagedVpnSession createdVpnSession = factory.create(requestedSessionToken);
            synchronized (this) {

                managedVpnSession = createdVpnSession;
            }
            if (requestedSessionToken.isActive()) {
                createdVpnSession.start();
            }
            VpnLifecycleStatusSnapshot nextStatus = null;
            synchronized (this) {
                if (sessionCancellationToken == requestedSessionToken && requestedSessionToken.isActive()) {
                    nextStatus = createAndStoreLifecycleStatus(VpnLifecycleState.RUNNING_UNVERIFIED,
                        createdVpnSession.getSessionDisplayName() + " running — connectivity unverified", false);
                }
            }
            if (nextStatus != null) {
                notifyLifecycleStatusObserver(nextStatus);
            }
        } catch (Exception | LinkageError startupFailure) {
            if (requestedSessionToken.isActive()) {

                reportSessionFailureAndRequestShutdown(requestedSessionToken,
                    "Startup failed: " + startupFailure.getClass().getSimpleName());
            }
        }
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
                if (snapshot.state == VpnLifecycleState.STOPPING) {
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
            VpnLifecycleStatusSnapshot nextStatus;
            synchronized (this) {
                sessionFailed = true;
                sessionCleanupFailed = true;
                sessionStopReason = "Cleanup incomplete: " + cleanupFailure.getClass().getSimpleName();
                nextStatus = createAndStoreLifecycleStatus(VpnLifecycleState.FAILED, sessionStopReason, false);
            }
            notifyLifecycleStatusObserver(nextStatus);
            return;
        }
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
            if (snapshot.state != VpnLifecycleState.RUNNING_UNVERIFIED || sessionCancellationToken == null) {
                return;
            }
            expectedSessionToken = sessionCancellationToken;
        }
        if (!healthCheckQueued.compareAndSet(false, true)) {
            return;
        }
        sessionLifecycleWorker.execute(() -> {
            try {
                ManagedVpnSession ownedVpnSession;
                synchronized (this) {

                    ownedVpnSession = sessionCancellationToken == expectedSessionToken && expectedSessionToken.isActive()
                        ? managedVpnSession : null;
                }
                if (ownedVpnSession != null) {
                    if (!ownedVpnSession.isSessionEngineHealthy()) {

                        reportSessionFailureAndRequestShutdown(expectedSessionToken, "Session engine stopped");

                    } else {

                        ownedVpnSession.updateSessionTrafficStatistics();
                    }
                }
            } catch (RuntimeException | LinkageError healthFailure) {
                reportSessionFailureAndRequestShutdown(expectedSessionToken, "Health check failed: " + healthFailure.getClass().getSimpleName());
            } finally {

                healthCheckQueued.set(false);
            }
        });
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
