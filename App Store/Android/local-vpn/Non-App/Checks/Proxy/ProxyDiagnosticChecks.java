package checks.proxy;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.core.resources.SocketProtection;
import java.net.DatagramSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class ProxyDiagnosticChecks {
    private ProxyDiagnosticChecks() {}

    private static TrafficForwardingPolicy policy(String expectedReason, CountDownLatch observed) throws Exception {
        return new TrafficForwardingPolicy("", "", "127.0.0.1", new LoopbackProtection(), (kind, detail) -> {
            TestExpectations.require(!detail.contains("bad-password"), "No submitted credential in log");
            if (kind.equals("ERROR " + expectedReason)) {
                observed.countDown();
            }
        });
    }

    private static void await(CountDownLatch observed, String reason) throws Exception {
        TestExpectations.require(observed.await(2, TimeUnit.SECONDS), "Missing diagnostic " + reason);
    }

    public static void rejectedPasswordReason() throws Exception {
        CountDownLatch observed = new CountDownLatch(1);
        try (LocalSocksServer server = new LocalSocksServer(new LoopbackProtection(),
                 policy("AUTH_REJECTED", observed));
             SocksTestClient client = new SocksTestClient(server)) {
            TestExpectations.equal(1, client.authenticate("bad-password"), "Password remains rejected");
            await(observed, "AUTH_REJECTED");
        }
    }

    public static void admissionReason() throws Exception {
        CountDownLatch observed = new CountDownLatch(1);
        List<SocksTestClient> held = new ArrayList<>();
        try (LocalSocksServer server = new LocalSocksServer(new LoopbackProtection(),
                 policy("ADMISSION_FULL", observed))) {
            try {
                for (int index = 0; index < 16; index++) {
                    SocksTestClient client = new SocksTestClient(server);
                    held.add(client);
                    TestExpectations.equal(0, client.authenticate(server.getProxyAuthenticationPassword()), "Admitted control");
                }
                try (SocksTestClient extra = new SocksTestClient(server)) {
                    await(observed, "ADMISSION_FULL");
                }
            } finally {
                for (SocksTestClient client : held) {
                    client.close();
                }
            }
        }
    }

    public static void protectionFailureReason() throws Exception {
        CountDownLatch observed = new CountDownLatch(1);
        SocketProtection rejected = new SocketProtection() {
            public boolean protectSocketFromVpnRouting(Socket socket) { return false; }
            public boolean protectSocketFromVpnRouting(DatagramSocket socket) { return false; }
        };
        try (LocalSocksServer server = new LocalSocksServer(rejected, policy("PROTECT_FAILED", observed));
             SocksTestClient client = new SocksTestClient(server)) {
            TestExpectations.equal(0, client.authenticate(server.getProxyAuthenticationPassword()), "Authenticated control");
            client.request(1, 12345, 1);
            await(observed, "PROTECT_FAILED");
        }
    }
}
