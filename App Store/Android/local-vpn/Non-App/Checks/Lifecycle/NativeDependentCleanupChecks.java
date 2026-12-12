package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.vpn.NativePacketEngineOwner;
import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class NativeDependentCleanupChecks {

    private NativeDependentCleanupChecks() {}

    private static final class ControlledEngine implements NativePacketEngineOwner.NativeEngineOperations {

        final CountDownLatch permitJoin = new CountDownLatch(1);
        final AtomicInteger stopCalls = new AtomicInteger();
        boolean joinSucceeds = true;
        boolean uncertainStart;

        public boolean startEngine(String configurationPath, int descriptor) {
            if (uncertainStart) {
                throw new IllegalStateException("Controlled startup uncertainty");
            }
            return true;
        }

        public boolean stopEngineAndJoinThread() {
            stopCalls.incrementAndGet();
            try {
                TestExpectations.require(permitJoin.await(3, TimeUnit.SECONDS), "Join barrier released");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
            return joinSucceeds;
        }

        public boolean isEngineRunning() { return false; }
    }

    public static void failedJoinRetainsDependentResources() throws Exception {

        ControlledEngine engine = new ControlledEngine();
        engine.joinSucceeds = false;
        engine.permitJoin.countDown();
        NativePacketEngineOwner owner = new NativePacketEngineOwner(engine, 1000);
        AtomicInteger dependentCloses = new AtomicInteger();
        SessionResourceRegistry dependencies = new SessionResourceRegistry();
        dependencies.registerOwnedSessionResource((Closeable) dependentCloses::incrementAndGet);
        owner.startPacketEngine("fixture", 10);

        expectDependentCleanupBlocked(owner, dependencies);
        expectDependentCleanupBlocked(owner, dependencies);
        TestExpectations.equal(0, dependentCloses.get(), "Failed join cannot release TUN or configuration");
        TestExpectations.equal(1, dependencies.getRetainedResourceCount(), "Dependent resource still owned");
        TestExpectations.equal(1, engine.stopCalls.get(), "Failed native Stop is not invoked again");
    }

    public static void lateJoinReleasesDependentResourcesOnce() throws Exception {

        ControlledEngine engine = new ControlledEngine();
        NativePacketEngineOwner owner = new NativePacketEngineOwner(engine, 20);
        AtomicInteger dependentCloses = new AtomicInteger();
        SessionResourceRegistry dependencies = new SessionResourceRegistry();
        dependencies.registerOwnedSessionResource((Closeable) dependentCloses::incrementAndGet);
        owner.startPacketEngine("fixture", 10);

        try {
            expectDependentCleanupBlocked(owner, dependencies);
            TestExpectations.equal(0, dependentCloses.get(), "Timed-out join retains dependencies");
        } finally {
            engine.permitJoin.countDown();
        }

        owner.requestCleanupAfterConfirmedTermination(dependencies).get(1, TimeUnit.SECONDS);
        owner.requestCleanupAfterConfirmedTermination(dependencies).get(1, TimeUnit.SECONDS);
        TestExpectations.equal(1, dependentCloses.get(), "Confirmed original join permits one dependent release");
        TestExpectations.equal(1, engine.stopCalls.get(), "Recovery observes original native operation");
    }

    public static void uncertainStartupRetainsDependentResources() throws Exception {

        ControlledEngine engine = new ControlledEngine();
        engine.uncertainStart = true;
        NativePacketEngineOwner owner = new NativePacketEngineOwner(engine, 20);
        AtomicInteger dependentCloses = new AtomicInteger();
        SessionResourceRegistry dependencies = new SessionResourceRegistry();
        dependencies.registerOwnedSessionResource((Closeable) dependentCloses::incrementAndGet);

        try {
            owner.startPacketEngine("fixture", 10);
            throw new AssertionError("Startup fixture must fail");
        } catch (IllegalStateException expected) {
            expectDependentCleanupBlocked(owner, dependencies);
        }

        TestExpectations.equal(0, dependentCloses.get(), "Unknown startup cannot release borrowed interface");
        TestExpectations.equal(0, engine.stopCalls.get(), "Unknown startup does not cause a blind Stop");
    }

    private static void expectDependentCleanupBlocked(NativePacketEngineOwner owner, SessionResourceRegistry dependencies) throws Exception {

        try {
            owner.requestCleanupAfterConfirmedTermination(dependencies);
            throw new AssertionError("Unconfirmed native ownership must block dependent cleanup");
        } catch (IOException expected) {
            TestExpectations.require(dependencies.getRetainedResourceCount() > 0, "Native dependency remains owned");
        }
    }
}
