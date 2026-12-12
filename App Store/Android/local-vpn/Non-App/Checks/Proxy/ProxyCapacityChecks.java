package checks.proxy;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.LocalSocksServer;
import java.util.ArrayList;
import java.util.List;

public final class ProxyCapacityChecks {

    private ProxyCapacityChecks() {}

    public static void pendingLoginsDoNotUseActiveSlots() throws Exception {

        List<SocksTestClient> pendingClients = new ArrayList<>();

        try (LocalSocksServer server = ProxyFixture.open()) {
            try {
                for (int index = 0; index < 15; index++) {
                    SocksTestClient pending = new SocksTestClient(server);
                    pendingClients.add(pending);
                    TestExpectations.equal(0, pending.authenticate(server.getProxyAuthenticationPassword()), "Pending authenticated client");
                }

                try (SocksTestClient first = new SocksTestClient(server)) {
                    TestExpectations.equal(0, first.authenticate(server.getProxyAuthenticationPassword()), "First active authentication");
                    first.request(3, 0, 0);

                    try (SocksTestClient second = new SocksTestClient(server)) {
                        TestExpectations.equal(0, second.authenticate(server.getProxyAuthenticationPassword()), "Pending clients leave active capacity available");
                        second.request(3, 0, 0);
                    }
                }
            } finally {
                for (SocksTestClient pending : pendingClients) {
                    pending.close();
                }
            }
        }
    }

    public static void activeLimitAndMixedShutdown() throws Exception {

        List<SocksTestClient> clients = new ArrayList<>();

        try (LocalSocksServer server = ProxyFixture.open()) {
            try {
                for (int index = 0; index < 16; index++) {
                    SocksTestClient active = new SocksTestClient(server);
                    clients.add(active);
                    TestExpectations.equal(0, active.authenticate(server.getProxyAuthenticationPassword()), "Active client authenticated");
                    active.request(3, 0, 0);
                }

                try (SocksTestClient extraActive = new SocksTestClient(server)) {
                    TestExpectations.equal(0, extraActive.authenticate(server.getProxyAuthenticationPassword()),
                        "Full active quota leaves authentication workers available");
                    extraActive.request(3, 0, 1);
                }

                for (int index = 0; index < 16; index++) {
                    SocksTestClient pending = new SocksTestClient(server);
                    clients.add(pending);
                    TestExpectations.equal(0, pending.authenticate(server.getProxyAuthenticationPassword()), "Separate pending capacity");
                }

                server.close();

                for (SocksTestClient client : clients) {
                    TestExpectations.equal(-1, client.input().read(), "Stop closes both pending and active clients");
                }
            } finally {
                for (SocksTestClient client : clients) {
                    client.close();
                }
            }
        }
    }

    public static void main(String[] arguments) throws Exception {

        pendingLoginsDoNotUseActiveSlots();
        System.out.println("PASS Pending logins do not use active slots");
    }
}
