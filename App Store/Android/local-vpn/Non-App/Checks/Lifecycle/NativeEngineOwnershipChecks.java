package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.vpn.NativePacketEngineOwner;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class NativeEngineOwnershipChecks {

    private NativeEngineOwnershipChecks() {}

    private static class NativeFixture implements NativePacketEngineOwner.NativeEngineOperations {

        final AtomicInteger stopCalls = new AtomicInteger();
        final CountDownLatch joinEntered = new CountDownLatch(1);
        final CountDownLatch permitJoin = new CountDownLatch(1);
        final CountDownLatch joinReturned = new CountDownLatch(1);
        boolean running;
        boolean joinResult = true;
        boolean failStart;
        boolean failStop;

        public boolean startEngine(String configurationPath, int interfaceDescriptor) {
            if (failStart) {
                throw new IllegalStateException("Controlled JNI startup uncertainty");
            }
            return true;
        }

        public boolean isEngineRunning() { return running; }

        public boolean stopEngineAndJoinThread() {
            stopCalls.incrementAndGet();
            joinEntered.countDown();
            try {
                if (!permitJoin.await(2, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Join barrier expired");
                }
                if (failStop) {
                    throw new IllegalStateException("Controlled JNI failure");
                }
                return joinResult;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            } finally {
                joinReturned.countDown();
            }
        }
    }

    public static void timeoutRetainsOwnerAndLaterJoinRecovers() throws Exception {
        NativeFixture nativeEngine = new NativeFixture();
        NativePacketEngineOwner owner = new NativePacketEngineOwner(nativeEngine, 25);
        owner.startPacketEngine("fixture", 10);
        try {
            expectRetainedInterface(owner);
            TestExpectations.require(nativeEngine.joinEntered.await(1, TimeUnit.SECONDS), "Native join running independently");
            TestExpectations.require(!owner.isPacketEngineRunning(), "Running false does not authorize interface release");
            expectRetainedInterface(owner);
            TestExpectations.equal(1, nativeEngine.stopCalls.get(), "Repeated timeout observes original stop operation");
        } finally {
            nativeEngine.permitJoin.countDown();
        }
        TestExpectations.require(nativeEngine.joinReturned.await(1, TimeUnit.SECONDS), "Controlled native join returns");
        owner.confirmTerminationBeforeInterfaceRelease();
        owner.confirmTerminationBeforeInterfaceRelease();
        TestExpectations.equal(1, nativeEngine.stopCalls.get(), "Confirmed cleanup does not repeat JNI stop");
    }

    public static void failedJoinNeverBecomesFalseSuccess() throws Exception {
        NativeFixture nativeEngine = new NativeFixture();
        nativeEngine.joinResult = false;
        nativeEngine.permitJoin.countDown();
        NativePacketEngineOwner owner = new NativePacketEngineOwner(nativeEngine, 1000);
        owner.startPacketEngine("fixture", 10);
        expectRetainedInterface(owner);
        expectRetainedInterface(owner);
        TestExpectations.equal(1, nativeEngine.stopCalls.get(), "Failed join cannot be retried through cleared native join flag");
    }

    public static void uncertainNativeCallsRetainInterface() throws Exception {
        NativeFixture startFailure = new NativeFixture();
        startFailure.failStart = true;
        NativePacketEngineOwner unknownStart = new NativePacketEngineOwner(startFailure, 1000);
        try {
            unknownStart.startPacketEngine("fixture", 10);
            throw new AssertionError("Startup fixture must fail");
        } catch (IllegalStateException expected) {
            expectRetainedInterface(unknownStart);
        }
        TestExpectations.equal(0, startFailure.stopCalls.get(), "Unknown startup cannot be certified by a blind stop");

        NativeFixture stopFailure = new NativeFixture();
        stopFailure.failStop = true;
        stopFailure.permitJoin.countDown();
        NativePacketEngineOwner unknownStop = new NativePacketEngineOwner(stopFailure, 1000);
        unknownStop.startPacketEngine("fixture", 10);
        expectRetainedInterface(unknownStop);
        expectRetainedInterface(unknownStop);
        TestExpectations.equal(1, stopFailure.stopCalls.get(), "Unknown stop outcome remains retained");
    }

    public static void exitedThreadStillRequiresJoin() throws Exception {
        NativeFixture nativeEngine = new NativeFixture();
        nativeEngine.running = false;
        nativeEngine.permitJoin.countDown();
        NativePacketEngineOwner owner = new NativePacketEngineOwner(nativeEngine, 1000);
        owner.startPacketEngine("fixture", 10);
        TestExpectations.require(!owner.isPacketEngineRunning(), "Fixture represents exited but joinable thread");
        owner.confirmTerminationBeforeInterfaceRelease();
        TestExpectations.equal(1, nativeEngine.stopCalls.get(), "Exited thread is joined before release");
    }

    private static void expectRetainedInterface(NativePacketEngineOwner owner) throws Exception {
        boolean releaseDenied = false;
        try {
            owner.confirmTerminationBeforeInterfaceRelease();
        } catch (IOException expected) {
            releaseDenied = expected.getMessage().contains("TUN retained");
        }
        TestExpectations.require(releaseDenied, "Unconfirmed native ownership must retain interface");
    }
}
