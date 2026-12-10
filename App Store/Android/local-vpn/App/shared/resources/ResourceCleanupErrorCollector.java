package com.chads.localvpn.core.resources;

import java.io.IOException;

public final class ResourceCleanupErrorCollector {

    private IOException collectedCleanupFailure;

    public void attempt(AutoCloseable resourceToClose) {

        try {

            resourceToClose.close();

        } catch (Exception | LinkageError resourceCleanupFailure) {

            if (collectedCleanupFailure == null) {

                collectedCleanupFailure = new IOException("Session cleanup incomplete");
            }

            collectedCleanupFailure.addSuppressed(resourceCleanupFailure);
        }
    }

    public void throwIfAny() throws IOException {

        if (collectedCleanupFailure != null) {

            throw collectedCleanupFailure;
        }
    }
}
