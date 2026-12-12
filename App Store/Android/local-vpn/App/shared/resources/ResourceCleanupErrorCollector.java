package com.chads.localvpn.core.resources;

import java.io.IOException;

public final class ResourceCleanupErrorCollector {

    private IOException collectedCleanupFailure;

    public void attemptResourceCleanup(AutoCloseable resourceToClose) {

        try {

            resourceToClose.close();

        } catch (Exception | LinkageError resourceCleanupFailure) {

            recordCleanupFailure(resourceCleanupFailure);
        }
    }

    public void recordCleanupFailure(Throwable resourceCleanupFailure) {

        if (collectedCleanupFailure == null) {
            collectedCleanupFailure = new IOException("Session cleanup incomplete");
        }

        collectedCleanupFailure.addSuppressed(resourceCleanupFailure);
    }

    public void throwCollectedCleanupErrors() throws IOException {

        if (collectedCleanupFailure != null) {

            throw collectedCleanupFailure;
        }
    }
}
