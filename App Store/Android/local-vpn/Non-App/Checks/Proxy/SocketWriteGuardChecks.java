package checks.proxy;

import checks.support.TestExpectations;
import com.chads.localvpn.core.concurrency.SocketWriteDeadline;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

public final class SocketWriteGuardChecks {

    private SocketWriteGuardChecks() {}

    public static void completedWriteRetiresCancellation() throws Exception {

        AtomicInteger canceled = new AtomicInteger();
        AtomicInteger writes = new AtomicInteger();
        SocketWriteDeadline.performWrite(80, writes::incrementAndGet, () -> {
            canceled.incrementAndGet();
            return CompletableFuture.completedFuture(null);
        });
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(140));
        TestExpectations.equal(1, writes.get(), "Successful write performed once");
        TestExpectations.equal(0, canceled.get(), "Retired write deadline cannot close later traffic");
    }

    public static void expiredWriteRequestsCancellationOnlyOnce() throws Exception {

        CountDownLatch canceled = new CountDownLatch(1);
        AtomicInteger cancellationCalls = new AtomicInteger();
        boolean expired = false;

        try {
            SocketWriteDeadline.performWrite(60, () -> {
                try {
                    TestExpectations.require(canceled.await(1, TimeUnit.SECONDS), "Cancellation reached writer");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new java.io.IOException(interrupted);
                }
            }, () -> {
                cancellationCalls.incrementAndGet();
                canceled.countDown();
                return CompletableFuture.completedFuture(null);
            });
        } catch (SocketWriteDeadline.WriteTimedOutException expected) {
            expired = true;
        }

        TestExpectations.require(expired, "A write completing after expiry is still a timeout");
        TestExpectations.equal(1, cancellationCalls.get(), "Timer and completion do not duplicate cancellation");
    }
}
