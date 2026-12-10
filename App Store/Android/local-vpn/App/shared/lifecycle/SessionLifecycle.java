package com.chads.localvpn.vpn.lifecycle;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class SessionLifecycle {
    private static final AtomicLong OWNERS = new AtomicLong();
    private static final AtomicReference<SessionLifecycle> RESOURCE_OWNER = new AtomicReference<>();
    private final long ownerId = OWNERS.incrementAndGet();
    private final Executor worker;
    private final Consumer<LifecycleSnapshot> observer;
    private final AtomicBoolean pollQueued = new AtomicBoolean();
    private long revision;
    private long generation;
    private SessionToken token;
    private ManagedSession backend;
    private boolean destroyed;
    private boolean failed;
    private boolean cleanupFailed;
    private String stopReason = "Stopped";
    private LifecycleSnapshot snapshot;

    public SessionLifecycle(Executor worker, Consumer<LifecycleSnapshot> observer) {
        this.worker = worker;
        this.observer = observer;
        snapshot = state(LifecycleState.STOPPED, "Stopped", true);
        publish(snapshot);
    }

    public static boolean resourcesAvailable() { return RESOURCE_OWNER.get() == null; }

    public synchronized LifecycleSnapshot snapshot() { return snapshot; }

    private LifecycleSnapshot state(LifecycleState state, String reason, boolean released) {
        snapshot = new LifecycleSnapshot(ownerId, generation,
            ++revision, state, reason, released);
        return snapshot;
    }

    private void publish(LifecycleSnapshot next) {
        try { observer.accept(next); } catch (RuntimeException ignoredObserver) {}
    }

    public boolean start(String label, ManagedSession.Factory factory) {
        SessionToken requested;
        LifecycleSnapshot next;
        synchronized (this) {
            if (destroyed || !snapshot.canStart() || !resourcesAvailable()) return false;
            token = requested = new SessionToken();
            generation = requested.id;
            failed = false;
            cleanupFailed = false;
            stopReason = "Stopped";
            next = state(LifecycleState.STARTING, "Starting " + label, false);
        }
        publish(next);
        worker.execute(() -> startOwned(requested, label, factory));
        return true;
    }

    private void startOwned(SessionToken requested, String label, ManagedSession.Factory factory) {
        if (!requested.isActive()) return;
        if (!RESOURCE_OWNER.compareAndSet(null, this)) {
            fail(requested, "Previous session cleanup incomplete");
            return;
        }
        try {
            ManagedSession created = factory.create(requested);
            synchronized (this) { backend = created; }
            if (requested.isActive()) created.start();
            LifecycleSnapshot next = null;
            synchronized (this) {
                if (token == requested && requested.isActive()) {
                    next = state(LifecycleState.RUNNING_UNVERIFIED,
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

    public void fail(SessionToken expected, String reason) { requestStop(expected, reason, true); }

    private void requestStop(SessionToken expected, String reason, boolean failure) {
        SessionToken closing;
        LifecycleSnapshot next;
        synchronized (this) {
            if (expected != null && token != expected) return;
            closing = token;
            if (closing == null) {
                next = state(failed ? LifecycleState.FAILED : LifecycleState.STOPPED,
                    failed ? stopReason : reason, true);
            } else {
                if (snapshot.state == LifecycleState.STOPPING) return;
                closing.cancel();
                failed |= failure;
                if (!failed || failure) stopReason = reason;
                next = state(LifecycleState.STOPPING, "Stopping: " + stopReason, false);
            }
        }
        publish(next);
        if (closing != null) worker.execute(() -> closeOwned(closing));
    }

    private void closeOwned(SessionToken closing) {
        ManagedSession owned;
        synchronized (this) {
            if (token != closing) return;
            closing.cancel();
            owned = backend;
        }
        try {
            if (owned != null) owned.close();
        } catch (Exception | LinkageError cleanupFailure) {
            LifecycleSnapshot next;
            synchronized (this) {
                failed = true;
                cleanupFailed = true;
                stopReason = "Cleanup incomplete: " + cleanupFailure.getClass().getSimpleName();
                next = state(LifecycleState.FAILED, stopReason, false);
            }
            publish(next);
            return;
        }
        LifecycleSnapshot next;
        synchronized (this) {
            if (token != closing) return;
            backend = null;
            RESOURCE_OWNER.compareAndSet(this, null);
            token = null;
            if (cleanupFailed) stopReason = "Cleanup recovered; previous failure recorded";
            next = state(failed ? LifecycleState.FAILED : LifecycleState.STOPPED, stopReason, true);
        }
        publish(next);
    }

    public void poll() {
        SessionToken expected;
        synchronized (this) {
            if (snapshot.state != LifecycleState.RUNNING_UNVERIFIED || token == null) return;
            expected = token;
        }
        if (!pollQueued.compareAndSet(false, true)) return;
        worker.execute(() -> {
            try {
                ManagedSession owned;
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
            if (token == null) return;
        }
        stop("Service destroyed");
    }
}
