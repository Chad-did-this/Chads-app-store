package com.chads.localvpn.core.resources;

import java.io.Closeable;
import java.util.concurrent.CompletableFuture;

public interface AsyncResourceCleanup extends Closeable {

    CompletableFuture<Void> requestResourceCleanup();
}
