package checks.proxy;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.EOFException;
import java.util.ArrayList;
import java.util.List;

public final class ProxyAdmissionBaseline {
    private ProxyAdmissionBaseline() {}

    public static void observeSeventeenthSession() throws Exception {
        List<SocksTestClient> admitted = new ArrayList<>();
        try (LocalSocksServer server = ProxyFixture.open()) {
            try {
                for (int index = 0; index < 16; index++) {
                    SocksTestClient client = new SocksTestClient(server);
                    admitted.add(client);
                    TestExpectations.equal(0, client.authenticate(server.getProxyAuthenticationPassword()), "Held session admitted");
                }

                try (SocksTestClient extra = new SocksTestClient(server)) {
                    try {
                        extra.authenticate(server.getProxyAuthenticationPassword());
                        System.out.println("OBSERVED C01: seventeenth session was admitted; baseline changed");
                    } catch (EOFException closed) {
                        System.out.println("OBSERVED C01: 16 authenticated sessions held; seventeenth closed before authentication reply");
                    }
                }
            } finally {
                for (SocksTestClient client : admitted) {
                    client.close();
                }
            }
        }
    }
}
