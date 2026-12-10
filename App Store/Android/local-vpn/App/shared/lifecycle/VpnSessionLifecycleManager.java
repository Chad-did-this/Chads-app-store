package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class VpnSessionLifecycleManager {
    private static final AtomicLong OWNERS = new AtomicLong();
    private static final AtomicReference<VpnSessionLifecycleManager> RESOURCE_OWNER = new AtomicReference<>();
    private final long ownerId = OWNERS.incrementAndGet();
    private final Executor worker;
    private final Consumer<VpnLifecycleStatusSnapshot> observer;
    private final AtomicBoolean pollQueued = new AtomicBoolean();
    private long revision;
    private long generation;
    private VpnSessionCancellationToken token;
    private ManagedVpnSession backend;
    private boolean destroyed;
    private boolean failed;
    private boolean cleanupFailed;
    private String stopReason = "Stopped";
    private VpnLifecycleStatusSnapshot snapshot;

    public VpnSessionLifecycleManager(Executor worker, Consumer<VpnLifecycleStatusSnapshot> observer) {
        this.worker = worker;
        this.observer = observer;
        snapshot = state(VpnLifecycleState.STOPPED, "Stopped", true);
        publish(snapshot);
    }

    public static boolean resourcesAvailable() {

        return RESOURCE_OWNER.get() == null;
    }

    public synchronized VpnLifecycleStatusSnapshot snapshot() {

        return snapshot;
    }

    private VpnLifecycleStatusSnapshot state(VpnLifecycleState state, String reason, boolean released) {
        snapshot = new VpnLifecycleStatusSnapshot(ownerId, generation,
            ++revision, state, reason, released);
        return snapshot;
    }

    private void publish(VpnLifecycleStatusSnapshot next) {
        try { observer.accept(next); } catch (RuntimeException ignoredObserver) {}
    }

    public boolean start(String label, ManagedVpnSession.Factory factory) {
        VpnSessionCancellationToken requested;
        VpnLifecycleStatusSnapshot next;
        synchronized (this) {
            if (destroyed || !snapshot.canStart() || !resourcesAvailable()) {
                return false;
            }
            token = requested = new VpnSessionCancellationToken();
            generation = requested.id;
            failed = false;
            cleanupFailed = false;
            stopReason = "Stopped";
            next = state(VpnLifecycleState.STARTING, "Starting " + label, false);
        }
        publish(next);
        worker.execute(() -> startOwned(requested, label, factory));
        return true;
    }

    private void startOwned(VpnSessionCancellationToken requested, String label, ManagedVpnSession.Factory factory) {
        if (!requested.isActive()) {
            return;
        }
        if (!RESOURCE_OWNER.compareAndSet(null, this)) {
            fail(requested, "Previous session cleanup incomplete");
            return;
        }
        try {
            ManagedVpnSession created = factory.create(requested);
            synchronized (this) { backend = created; }
            if (requested.isActive()) created.start();
            VpnLifecycleStatusSnapshot next = null;
            synchronized (this) {
                if (token == requested && requested.isActive()) {
                    next = state(VpnLifecycleState.RUNNING_UNVERIFIED,
                        created.label() + " running — connectivity unverified", false);
                }
            }
            if (next != null) publish(next);
        } catch (Exception | LinkageError startupFailure) {
            if (requested.isActive()) fail(requested,
                "Startup failed: " + startupFailure.getClass().getSimpleName());
        }
    }

    public void stop(String reason) { requestStop(null, reason, false); }

    public void fail(VpnSessionCancellationToken expected, String reason) { requestStop(expected, reason, true); }

    private void requestStop(VpnSessionCancellationToken expected, String reason, boolean failure) {
        VpnSessionCancellationToken closing;
        VpnLifecycleStatusSnapshot next;
        synchronized (this) {
            if (expected != null && token != expected) {
                return;
            }
            closing = token;
            if (closing == null) {
                next = state(failed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED,
                    failed ? stopReason : reason, true);
            } else {
                if (snapshot.state == VpnLifecycleState.STOPPING) {
                    return;
                }
                closing.cancel();
                failed |= failure;
                if (!failed || failure) stopReason = reason;
                next = state(VpnLifecycleState.STOPPING, "Stopping: " + stopReason, false);
            }
        }
        publish(next);
        if (closing != null) worker.execute(() -> closeOwned(closing));
    }

    private void closeOwned(VpnSessionCancellationToken closing) {
        ManagedVpnSession owned;
        synchronized (this) {
            if (token != closing) {
                return;
            }
            closing.cancel();
            owned = backend;
        }
        try {
            if (owned != null) owned.close();
        } catch (Exception | LinkageError cleanupFailure) {
            VpnLifecycleStatusSnapshot next;
            synchronized (this) {
                failed = true;
                cleanupFailed = true;
                stopReason = "Cleanup incomplete: " + cleanupFailure.getClass().getSimpleName();
                next = state(VpnLifecycleState.FAILED, stopReason, false);
            }
            publish(next);
            return;
        }
        VpnLifecycleStatusSnapshot next;
        synchronized (this) {
            if (token != closing) {
                return;
            }
            backend = null;
            RESOURCE_OWNER.compareAndSet(this, null);
            token = null;
            if (cleanupFailed) stopReason = "Cleanup recovered; previous failure recorded";
            next = state(failed ? VpnLifecycleState.FAILED : VpnLifecycleState.STOPPED, stopReason, true);
        }
        publish(next);
    }

    public void poll() {
        VpnSessionCancellationToken expected;
        synchronized (this) {
            if (snapshot.state != VpnLifecycleState.RUNNING_UNVERIFIED || token == null) {
                return;
            }
            expected = token;
        }
        if (!pollQueued.compareAndSet(false, true)) {
            return;
        }
        worker.execute(() -> {
            try {
                ManagedVpnSession owned;
                synchronized (this) { owned = token == expected && expected.isActive() ? backend : null; }
                if (owned != null) {
                    if (!owned.healthy()) fail(expected, "Session engine stopped");
                    else owned.sample();
                }
            } catch (RuntimeException | LinkageError healthFailure) {
                fail(expected, "Health check failed: " + healthFailure.getClass().getSimpleName());
            } finally { pollQueued.set(false); }
        });
    }

    public void destroy() {
        synchronized (this) {
            destroyed = true;
            if (token == null) {
                return;
            }
        }
        stop("Service destroyed");
    }
}
