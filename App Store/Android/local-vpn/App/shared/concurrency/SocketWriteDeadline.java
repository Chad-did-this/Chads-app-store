package com.chads.localvpn.core.concurrency;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

public final class SocketWriteDeadline implements AutoCloseable {

    @FunctionalInterface
    public interface WriteOperation {

        void write() throws IOException;
    }

    public static final class WriteTimedOutException extends SocketTimeoutException {

        private WriteTimedOutException(IOException originalFailure) {

            super("Client socket write deadline expired");

            if (originalFailure != null) {
                initCause(originalFailure);
            }
        }
    }

    private final long deadlineNanoseconds;
    private final Supplier<CompletableFuture<Void>> requestOwnedSocketCancellation;
    private final AtomicBoolean cancellationRequested = new AtomicBoolean();
    private final ScheduledFuture<?> scheduledCancellation;
    private boolean writeCompleted;
    private boolean deadlineExpired;

    private SocketWriteDeadline(int timeoutMilliseconds, Supplier<CompletableFuture<Void>> requestOwnedSocketCancellation) {

        if (timeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive socket write budget required");
        }

        this.requestOwnedSocketCancellation = requestOwnedSocketCancellation;
        deadlineNanoseconds = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMilliseconds);
        scheduledCancellation = NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(
            this::expireWriteDeadline, timeoutMilliseconds, TimeUnit.MILLISECONDS);
    }

    public static void performWrite(int timeoutMilliseconds, WriteOperation operation,
            Supplier<CompletableFuture<Void>> requestOwnedSocketCancellation) throws IOException {

        try (SocketWriteDeadline deadline = new SocketWriteDeadline(timeoutMilliseconds, requestOwnedSocketCancellation)) {
            try {
                operation.write();
                deadline.confirmWriteCompleted();
            } catch (IOException writeFailure) {
                if (deadline.hasWriteDeadlineExpired()) {
                    deadline.requestSocketCancellationOnce();
                    throw new WriteTimedOutException(writeFailure);
                }

                throw writeFailure;
            }
        }
    }

    private void expireWriteDeadline() {

        synchronized (this) {
            if (writeCompleted) {
                return;
            }

            deadlineExpired = true;
        }

        requestSocketCancellationOnce();
    }

    private void requestSocketCancellationOnce() {

        if (cancellationRequested.compareAndSet(false, true)) {
            requestOwnedSocketCancellation.get();
        }
    }

    private synchronized boolean hasWriteDeadlineExpired() {

        return deadlineExpired || (!writeCompleted && deadlineNanoseconds - System.nanoTime() <= 0);
    }

    private void confirmWriteCompleted() throws IOException {

        synchronized (this) {
            if (!hasWriteDeadlineExpired()) {
                writeCompleted = true;
                return;
            }

            deadlineExpired = true;
        }

        requestSocketCancellationOnce();
        throw new WriteTimedOutException(null);
    }

    @Override
    public synchronized void close() {

        writeCompleted = true;
        scheduledCancellation.cancel(false);
    }
}
