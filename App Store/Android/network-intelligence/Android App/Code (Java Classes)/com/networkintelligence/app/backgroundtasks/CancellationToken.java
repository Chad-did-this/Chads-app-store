package com.networkintelligence.app.backgroundtasks;

import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

public final class CancellationToken {
    private final Set<Runnable> cleanupActions = new LinkedHashSet<>();
    private volatile boolean cancelled;


    public boolean isCancelled() {
        return cancelled || Thread.currentThread().isInterrupted();
    }


    public void throwIfCancelled() throws InterruptedIOException {
        if (isCancelled()) {
            throw new InterruptedIOException("Diagnostics cancelled.");
        }
    }


    public Registration register(Runnable cleanupAction) {
        synchronized (this) {
            if (!cancelled) {
                cleanupActions.add(cleanupAction);
                return () -> remove(cleanupAction);
            }
        }

        runCleanup(cleanupAction);
        return () -> { };
    }


    public void cancel() {
        ArrayList<Runnable> actions;

        synchronized (this) {
            if (cancelled) {
                return;
            }

            cancelled = true;
            actions = new ArrayList<>(cleanupActions);
            cleanupActions.clear();
        }

        for (Runnable action : actions) {
            runCleanup(action);
        }
    }


    private synchronized void remove(Runnable cleanupAction) {
        cleanupActions.remove(cleanupAction);
    }


    private static void runCleanup(Runnable cleanupAction) {
        try {
            cleanupAction.run();
        } catch (RuntimeException ignored) {
        }
    }


    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
