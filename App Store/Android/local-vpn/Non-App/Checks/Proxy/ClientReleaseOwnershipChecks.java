package com.chads.localvpn.forward;

import checks.support.TestExpectations;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ClientReleaseOwnershipChecks {

    private ClientReleaseOwnershipChecks() {}

    public static void pendingClientCloseRetainsCapacitySlot() throws Exception {

        SocksConnectionAdmission admission = new SocksConnectionAdmission(1);
        CountDownLatch closeEntered = new CountDownLatch(1);
        CountDownLatch permitClose = new CountDownLatch(1);
        AtomicInteger closes = new AtomicInteger();
        Socket client = new Socket() {
            @Override
            public void close() throws IOException {
                closes.incrementAndGet();
                closeEntered.countDown();
                try {
                    TestExpectations.require(permitClose.await(4, TimeUnit.SECONDS), "Client close barrier released");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }
            }
        };

        TestExpectations.require(admission.tryAdmitClientConnection(client), "Client owns the only slot");
        CompletableFuture<Void> release = CompletableFuture.runAsync(() -> {
            try {
                admission.releaseAdmittedClientConnection(client);
            } catch (IOException failure) {
                throw new IllegalStateException(failure);
            }
        });

        try (Socket replacement = new Socket()) {
            try {
                TestExpectations.require(closeEntered.await(1, TimeUnit.SECONDS), "Client release entered");
                TestExpectations.require(!admission.tryAdmitClientConnection(replacement), "Pending close cannot free its slot");
            } finally {
                permitClose.countDown();
                release.get(2, TimeUnit.SECONDS);
            }

            TestExpectations.require(admission.tryAdmitClientConnection(replacement), "Confirmed close frees slot");
            admission.releaseAdmittedClientConnection(replacement);
        }

        admission.requestAdmittedClientCleanup().get(1, TimeUnit.SECONDS);
        TestExpectations.equal(1, closes.get(), "Client socket released once");
    }

    public static void retiredClientHandlerDoesNotBeginNetworking() throws Exception {

        SocksClientHandler handler = new SocksClientHandler(null, null, null, () -> false, null, null);

        try (Socket client = new Socket() {
            @Override
            public java.io.InputStream getInputStream() {
                throw new AssertionError("Retired handler must not begin reading or authenticating");
            }
        }) {
            handler.handleClientConnection(client);
        }
    }

    public static void failedClientCloseStopsFurtherAdmission() throws Exception {

        SocksConnectionAdmission admission = new SocksConnectionAdmission(1);
        AtomicInteger closes = new AtomicInteger();
        Socket client = new Socket() {
            @Override
            public void close() throws IOException {
                if (closes.incrementAndGet() == 1) {
                    throw new IOException("Controlled client close failure");
                }
            }
        };

        TestExpectations.require(admission.tryAdmitClientConnection(client), "Client admitted");

        try {
            admission.releaseAdmittedClientConnection(client);
            throw new AssertionError("First close deliberately fails");
        } catch (IOException expected) {
            TestExpectations.require(!admission.isClientAdmissionHealthy(), "Incomplete close stops client admission");
        }

        try (Socket replacement = new Socket()) {
            TestExpectations.require(!admission.tryAdmitClientConnection(replacement), "Retired admission cannot accept replacement");
        }

        admission.requestAdmittedClientCleanup().get(1, TimeUnit.SECONDS);
        TestExpectations.equal(2, closes.get(), "Completed failed close safely retried for cleanup");
    }
}
