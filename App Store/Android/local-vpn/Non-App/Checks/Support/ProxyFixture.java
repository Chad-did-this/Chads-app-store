package checks.support;

import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.IOException;
import java.net.InetAddress;

public final class ProxyFixture {
    private ProxyFixture() {}

    public static InetAddress loopback() throws IOException {
        return InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
    }

    public static TrafficForwardingPolicy policy(String domains, String destinations) throws IOException {
        return new TrafficForwardingPolicy(domains, destinations, "127.0.0.1",
            new LoopbackProtection(), (kind, detail) -> {});
    }

    public static LocalSocksServer open() throws IOException {
        return new LocalSocksServer(new LoopbackProtection(), policy("", ""));
    }
}
