package checks.tcp;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public final class TcpProgressChecks {
    private TcpProgressChecks() {}

    public static void oneWayProgressSurvivesQuietReverse() throws Exception {
        try (ServerSocket target = new ServerSocket(0, 1, ProxyFixture.loopback());
             LocalSocksServer proxy = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""), 350);
             SocksTestClient client = new SocksTestClient(proxy)) {
            target.setSoTimeout(2000);
            CompletableFuture<Void> complete = new CompletableFuture<>();
            Thread server = new Thread(() -> {
                try (Socket peer = target.accept()) {
                    peer.setSoTimeout(3000);
                    for (int index = 0; index < 16; index++) {
                        TestExpectations.equal(index, peer.getInputStream().read(), "One-way payload preserved");
                    }
                    peer.getOutputStream().write(99); peer.shutdownOutput();
                    complete.complete(null);
                } catch (Exception | AssertionError error) { complete.completeExceptionally(error); }
            }, "test-one-way-tcp");
            server.setDaemon(true); server.start();
            try {
                TestExpectations.equal(0, client.authenticate(proxy.getProxyAuthenticationPassword()), "Progress authentication");
                client.request(1, target.getLocalPort(), 0);
                for (int index = 0; index < 16; index++) {
                    client.output().write(index); client.output().flush();
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
                }
                client.finishSending();
                TestExpectations.equal(99, client.input().read(), "Quiet reverse leg survives ongoing upload");
                complete.get(3, TimeUnit.SECONDS);
            } finally {
                client.close(); target.close(); proxy.close(); server.join(2000);
                TestExpectations.require(!server.isAlive(), "One-way fixture reclaimed");
            }
        }
    }

    public static void idleFlowClosesBothSockets() throws Exception {
        try (ServerSocket target = new ServerSocket(0, 1, ProxyFixture.loopback());
             LocalSocksServer proxy = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""), 180);
             SocksTestClient client = new SocksTestClient(proxy)) {
            target.setSoTimeout(2000);
            TestExpectations.equal(0, client.authenticate(proxy.getProxyAuthenticationPassword()), "Idle authentication");
            client.request(1, target.getLocalPort(), 0);
            try (Socket peer = target.accept()) {
                peer.setSoTimeout(2000);
                TestExpectations.equal(-1, client.input().read(), "Idle control closed");
                TestExpectations.equal(-1, peer.getInputStream().read(), "Idle upstream closed");
            }
        }
    }

    public static void blockedWriteIsCanceled() throws Exception {
        try (ServerSocket target = new ServerSocket(0, 1, ProxyFixture.loopback());
             LocalSocksServer proxy = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""), 200);
             SocksTestClient client = new SocksTestClient(proxy)) {
            target.setSoTimeout(2000);
            TestExpectations.equal(0, client.authenticate(proxy.getProxyAuthenticationPassword()), "Blocked write authentication");
            client.request(1, target.getLocalPort(), 0);
            try (Socket peer = target.accept()) {
                CompletableFuture<Boolean> stopped = new CompletableFuture<>();
                Thread writer = new Thread(() -> {
                    try {
                        byte[] chunk = new byte[16384];
                        for (int index = 0; index < 1024; index++) client.output().write(chunk);
                        stopped.complete(false);
                    } catch (IOException expected) { stopped.complete(true); }
                }, "test-blocked-tcp-writer");
                writer.setDaemon(true); writer.start();
                try {
                    TestExpectations.require(stopped.get(4, TimeUnit.SECONDS), "Stalled write ends when whole flow becomes idle");
                } finally {
                    client.close(); proxy.close(); writer.join(2000);
                    TestExpectations.require(!writer.isAlive(), "Blocked writer reclaimed");
                }
            }
        }
    }
}
