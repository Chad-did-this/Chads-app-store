package checks.proxy;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import checks.support.LoopbackProtection;
import com.chads.localvpn.forward.LocalSocksServer;

public final class ProxyAuthenticationChecks {
    private ProxyAuthenticationChecks() {}

    public static void passwordRejection() throws Exception {
        try (LocalSocksServer server = ProxyFixture.open();
             SocksTestClient client = new SocksTestClient(server)) {
            TestExpectations.equal(1, client.authenticate("bad-password"), "Wrong password rejected");
        }
    }

    public static void destinationDenial() throws Exception {
        try (LocalSocksServer server = new LocalSocksServer(new LoopbackProtection(),
                 ProxyFixture.policy("", "port:443"));
             SocksTestClient client = new SocksTestClient(server)) {
            TestExpectations.equal(0, client.authenticate(server.getProxyAuthenticationPassword()), "Valid password accepted");
            client.request(1, 443, 2);
        }
    }
}
