package checks.lifecycle;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ResourceAcquisitionChecks {

    private ResourceAcquisitionChecks() {}

    public static void pendingAcquisitionPreventsFalseRelease() throws Exception {

        SessionResourceRegistry registry = new SessionResourceRegistry();
        CountDownLatch acquisitionEntered = new CountDownLatch(1);
        CountDownLatch finishAcquisition = new CountDownLatch(1);
        AtomicInteger closeCount = new AtomicInteger();
        AtomicInteger independentCloseCount = new AtomicInteger();
        registry.registerOwnedSessionResource((Closeable) independentCloseCount::incrementAndGet);

        CompletableFuture<Boolean> pendingAcquisition = CompletableFuture.supplyAsync(() -> {
            try {
                registry.acquireOwnedSessionResource(() -> {
                    acquisitionEntered.countDown();
                    try {
                        TestExpectations.require(finishAcquisition.await(3, TimeUnit.SECONDS), "Acquisition barrier released");
                    } catch (InterruptedException interruption) {
                        Thread.currentThread().interrupt();
                        throw new IOException(interruption);
                    }
                    return (Closeable) closeCount::incrementAndGet;
                });
                return false;
            } catch (IOException expectedCancellation) {
                return true;
            }
        });

        try {
            TestExpectations.require(acquisitionEntered.await(1, TimeUnit.SECONDS), "Acquisition reserved before blocking");
            expectIncompleteCleanup(registry);
            TestExpectations.equal(1, registry.getPendingAcquisitionCount(), "Outstanding acquisition remains identifiable");
            TestExpectations.equal(1, independentCloseCount.get(), "Pending acquisition does not prevent independent cleanup");
        } finally {
            finishAcquisition.countDown();
            TestExpectations.require(pendingAcquisition.get(2, TimeUnit.SECONDS), "Canceled acquisition cannot hand out resource");
            registry.close();
        }

        TestExpectations.equal(1, closeCount.get(), "Late acquisition released exactly once");
        TestExpectations.equal(0, registry.getPendingAcquisitionCount(), "Acquisition reservation released");
        TestExpectations.equal(0, registry.getRetainedResourceCount(), "No late orphan");
    }

    public static void canceledRegistryDoesNotBeginAcquisition() throws Exception {

        SessionResourceRegistry registry = new SessionResourceRegistry();
        AtomicInteger acquisitions = new AtomicInteger();
        registry.close();

        try {
            registry.acquireOwnedSessionResource(() -> {
                acquisitions.incrementAndGet();
                return (Closeable) () -> {};
            });
            throw new AssertionError("Closed registry must reject acquisition");
        } catch (IOException expected) {
            TestExpectations.equal(0, acquisitions.get(), "No resource created after cancellation");
        }
    }

    public static void failedAcquisitionReleasesReservation() throws Exception {

        SessionResourceRegistry registry = new SessionResourceRegistry();

        try {
            registry.acquireOwnedSessionResource(() -> {
                throw new IOException("Controlled acquisition failure");
            });
            throw new AssertionError("Fixture must fail acquisition");
        } catch (IOException expected) {
            TestExpectations.equal(0, registry.getPendingAcquisitionCount(), "Failed acquisition releases reservation");
        }

        registry.close();
    }

    public static void proxyConstructionDoesNotAcquireListener() throws Exception {

        LocalSocksServer proxy = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""));

        try {
            TestExpectations.require(!proxy.isProxyHealthy(), "Constructed proxy has not started processing");

            try {
                proxy.getProxyListeningPort();
                throw new AssertionError("Listener must not exist before explicit startup");
            } catch (IllegalStateException expected) {
                proxy.startProxy();
                TestExpectations.require(proxy.getProxyListeningPort() > 0, "Explicit startup establishes listener");
            }
        } finally {
            proxy.close();
        }

        try {
            proxy.startProxy();
            throw new AssertionError("Closed proxy must not restart");
        } catch (IOException expected) {
            TestExpectations.require(!proxy.isProxyHealthy(), "Canceled proxy remains stopped");
        }

        LocalSocksServer unstarted = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""));
        unstarted.close();
        unstarted.close();
    }

    private static void expectIncompleteCleanup(SessionResourceRegistry registry) throws Exception {

        try {
            registry.close();
            throw new AssertionError("Pending acquisition cannot be reported as released");
        } catch (IOException expected) {
            TestExpectations.require(expected.getSuppressed().length > 0, "Incomplete ownership has a diagnostic");
        }
    }
}
