package checks.tcp;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TcpEchoFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;

public final class TcpForwardingChecks {
    private TcpForwardingChecks() {}

    public static void payloadAndHalfClose() throws Exception {
        exchange(false);
    }

    public static void boundEndpointRequirement() throws Exception {
        exchange(true);
    }

    private static void exchange(boolean verifyBoundEndpoint) throws Exception {
        try (LocalSocksServer server = ProxyFixture.open();
             TcpEchoFixture echo = new TcpEchoFixture();
             SocksTestClient client = new SocksTestClient(server)) {
            TestExpectations.equal(0, client.authenticate(server.getProxyAuthenticationPassword()), "TCP authentication");
            SocksEndpointAddress bound = client.request(1, echo.port(), 0);
            int actualUpstreamPort = echo.upstreamBoundPort();
            byte[] payload = {1, 2, 3, 4};
            client.output().write(payload);
            client.output().flush();
            client.finishSending();
            byte[] returned = client.input().readNBytes(payload.length);
            TestExpectations.equalBytes(payload, returned, "TCP preserves payload across half-close");
            echo.awaitCompletion();
            TestExpectations.counterEventually(payload.length, server.forwardedSentByteCount, "TCP successful-send bytes");
            TestExpectations.counterEventually(payload.length, server.forwardedReceivedByteCount, "TCP successful-reply bytes");

            if (verifyBoundEndpoint) {
                TestExpectations.require(bound.endpointIpAddress.equals(ProxyFixture.loopback()), "T03: bound address is the actual loopback source");
                TestExpectations.equal(actualUpstreamPort, bound.endpointPortNumber,
                    "T03: SOCKS success bound port must match actual upstream connection");
            }
        }
    }
}
