package checks.udp;

import checks.support.ProxyFixture;
import checks.support.SocksTestClient;
import checks.support.TestExpectations;
import checks.support.UdpEchoFixture;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.Arrays;

public final class UdpForwardingChecks {
    private UdpForwardingChecks() {}

    public static void payloadRoundTrip() throws Exception {
        try (LocalSocksServer server = ProxyFixture.open();
             UdpEchoFixture echo = new UdpEchoFixture();
             SocksTestClient control = new SocksTestClient(server);
             DatagramSocket client = new DatagramSocket(0, ProxyFixture.loopback())) {
            client.setSoTimeout(3000);
            TestExpectations.equal(0, control.authenticate(server.getProxyAuthenticationPassword()), "UDP authentication");
            SocksEndpointAddress relay = control.request(3, client.getLocalPort(), 0);

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream frameWriter = new DataOutputStream(bytes);
            frameWriter.write(new byte[] {0, 0, 0});
            new SocksEndpointAddress(ProxyFixture.loopback(), echo.port()).writeSocksEndpointAddress(frameWriter);
            frameWriter.write(new byte[] {9, 8, 7});
            byte[] frame = bytes.toByteArray();

            client.send(new DatagramPacket(frame, frame.length, relay.endpointIpAddress, relay.endpointPortNumber));
            DatagramPacket response = new DatagramPacket(new byte[128], 128);
            client.receive(response);
            TestExpectations.equalBytes(frame, Arrays.copyOf(response.getData(), response.getLength()),
                "UDP preserves source frame and payload");
            echo.awaitCompletion();
            TestExpectations.counterEventually(3, server.forwardedSentByteCount, "UDP successful-send bytes");
            TestExpectations.counterEventually(3, server.forwardedReceivedByteCount, "UDP successful-reply bytes");
        }
    }
}
