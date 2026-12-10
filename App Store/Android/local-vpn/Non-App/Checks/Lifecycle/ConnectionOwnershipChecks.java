package checks.lifecycle;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ConnectionOwnershipChecks {
    private ConnectionOwnershipChecks() {}

    public static void failedCloseRetainedAndRetried() throws Exception {
        SessionResourceRegistry resources = new SessionResourceRegistry();
        AtomicInteger failed = new AtomicInteger();
        AtomicInteger other = new AtomicInteger();
        resources.registerOwnedSessionResource((Closeable) () -> {
            if (failed.incrementAndGet() == 1) throw new IOException("Controlled close failure");
        });
        resources.registerOwnedSessionResource((Closeable) other::incrementAndGet);
        boolean reported = false;
        try { resources.close(); } catch (IOException expected) { reported = true; }
        TestExpectations.require(reported, "Unconfirmed release reported");
        TestExpectations.equal(1, other.get(), "Unrelated close still attempted");
        TestExpectations.equal(1, resources.getRetainedResourceCount(), "Failed owner retained for retry");
        resources.close();
        TestExpectations.equal(0, resources.getRetainedResourceCount(), "Retry confirms all releases");
        AtomicInteger late = new AtomicInteger();
        boolean rejected = false;
        try { resources.registerOwnedSessionResource((Closeable) late::incrementAndGet); } catch (IOException expected) { rejected = true; }
        TestExpectations.require(rejected, "Acquisition after cancellation rejected");
        TestExpectations.equal(1, late.get(), "Late resource immediately closed");
        TestExpectations.equal(0, resources.getRetainedResourceCount(), "No late orphan retained after successful close");
    }

    public static void stopClosesBlockedTcp() throws Exception {
        AtomicReference<Socket> upstream = new AtomicReference<>();
        SocketProtection protection = new SocketProtection() {
            public boolean protectSocketFromVpnRouting(Socket socket) { upstream.set(socket); return true; }
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) { return true; }
        };
        try (ServerSocket listener = new ServerSocket(0, 1, ProxyFixture.loopback());
             LocalSocksServer proxy = new LocalSocksServer(protection, ProxyFixture.policy("", ""));
             SocksTestClient client = new SocksTestClient(proxy)) {
            listener.setSoTimeout(2000);
            TestExpectations.equal(0, client.authenticate(proxy.getProxyAuthenticationPassword()), "Teardown authentication");
            client.request(1, listener.getLocalPort(), 0);
            try (Socket peer = listener.accept()) {
                peer.setSoTimeout(2000);
                proxy.cancelProxyConnections();
                TestExpectations.require(upstream.get().isClosed(), "Stop directly closes protected upstream socket");
                TestExpectations.equal(-1, peer.getInputStream().read(), "Blocked peer sees shutdown");
                proxy.close();
            }
        }
    }

    public static void stopDuringSocketAcquisition() throws Exception {
        CountDownLatch protecting = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Socket> upstream = new AtomicReference<>();
        SocketProtection protection = new SocketProtection() {
            public boolean protectSocketFromVpnRouting(Socket socket) {
                upstream.set(socket); protecting.countDown();
                try { return release.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return false; }
            }
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) { return true; }
        };
        try (LocalSocksServer proxy = new LocalSocksServer(protection, ProxyFixture.policy("", ""));
             SocksTestClient client = new SocksTestClient(proxy)) {
            TestExpectations.equal(0, client.authenticate(proxy.getProxyAuthenticationPassword()), "Acquisition authentication");
            CompletableFuture<Boolean> request = new CompletableFuture<>();
            Thread caller = new Thread(() -> {
                try { client.request(1, 12345, 0); request.complete(false); }
                catch (IOException expected) { request.complete(true); }
            }, "test-connect-cancellation");
            caller.setDaemon(true); caller.start();
            try {
                TestExpectations.require(protecting.await(2, TimeUnit.SECONDS), "Connect reached controlled acquisition barrier");
                proxy.cancelProxyConnections();
                TestExpectations.require(upstream.get().isClosed(), "Unconnected upstream already belongs to session");
                release.countDown();
                TestExpectations.require(request.get(2, TimeUnit.SECONDS), "Canceled connect cannot publish success");
                proxy.close();
            } finally {
                release.countDown(); caller.join(2000);
                TestExpectations.require(!caller.isAlive(), "Connect fixture reclaimed");
            }
        }
    }
}
