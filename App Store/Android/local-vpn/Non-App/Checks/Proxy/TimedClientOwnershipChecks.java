package com.chads.localvpn.forward;

import checks.support.TestExpectations;
import com.chads.localvpn.core.concurrency.NetworkDeadlineScheduler;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class TimedClientOwnershipChecks {

    private TimedClientOwnershipChecks() {}

    public static void timedCleanupRetainsActiveCapacityWithoutBlockingDeadlines() throws Exception {

        SocksConnectionAdmission admission = new SocksConnectionAdmission(1, 1);
        CountDownLatch closeEntered = new CountDownLatch(1);
        CountDownLatch allowClose = new CountDownLatch(1);
        AtomicInteger closes = new AtomicInteger();
        Socket active = new Socket() {
            @Override
            public void close() throws IOException {

                closes.incrementAndGet();
                closeEntered.countDown();

                try {
                    if (!allowClose.await(4, TimeUnit.SECONDS)) {
                        throw new IOException("Controlled close guard expired");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }
            }
        };

        try (Socket pending = new Socket()) {
            TestExpectations.require(admission.tryAdmitClientConnection(active), "First client pending");
            TestExpectations.require(admission.tryActivateClientConnection(active), "First client active");
            TestExpectations.require(admission.tryAdmitClientConnection(pending), "Pending quota remains independent");
            CompletableFuture<Void> cleanup = admission.requestClientConnectionCleanup(active);

            try {
                TestExpectations.require(closeEntered.await(1, TimeUnit.SECONDS), "Owned close started");
                TestExpectations.require(cleanup == admission.requestClientConnectionCleanup(active), "Repeated cancellation reuses confirmation");
                TestExpectations.require(!admission.tryActivateClientConnection(pending), "Unconfirmed close retains active slot");
                CountDownLatch independentTimer = new CountDownLatch(1);
                NetworkDeadlineScheduler.scheduleNetworkDeadlineCallback(independentTimer::countDown, 10, TimeUnit.MILLISECONDS);
                TestExpectations.require(independentTimer.await(300, TimeUnit.MILLISECONDS), "Blocked close cannot occupy deadline thread");
            } finally {
                allowClose.countDown();
                cleanup.get(2, TimeUnit.SECONDS);
            }

            TestExpectations.require(admission.tryActivateClientConnection(pending), "Confirmed close returns active capacity");
            admission.releaseAdmittedClientConnection(pending);
            admission.requestAdmittedClientCleanup().get(1, TimeUnit.SECONDS);
            TestExpectations.equal(1, closes.get(), "One physical close despite repeated requests");
        } finally {
            allowClose.countDown();
        }
    }
}
