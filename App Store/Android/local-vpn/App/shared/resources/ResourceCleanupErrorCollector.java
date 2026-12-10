package com.chads.localvpn.core.resources;

import java.io.IOException;

public final class ResourceCleanupErrorCollector {
    private IOException failure;

    public void attempt(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception | LinkageError error) {
            if (failure == null) failure = new IOException("Session cleanup incomplete");
            failure.addSuppressed(error);
        }
    }

    public void throwIfAny() throws IOException {
        if (failure != null) throw failure;
    }
}
