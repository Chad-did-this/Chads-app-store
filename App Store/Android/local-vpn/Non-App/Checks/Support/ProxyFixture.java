package checks.support;

import com.chads.localvpn.forward.TrafficForwardingPolicy;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.IOException;
import java.net.InetAddress;
import com.chads.localvpn.core.resources.SocketProtection;
import com.chads.localvpn.data.NetworkLimits;

public final class ProxyFixture {
    private ProxyFixture() {}

    public static InetAddress loopback() throws IOException {
        return InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
    }

    public static TrafficForwardingPolicy policy(String domains, String destinations) throws IOException {
        return new TrafficForwardingPolicy(domains, destinations, "127.0.0.1",
            new LoopbackProtection(), (kind, detail) -> {});
    }

    public static LocalSocksServer open(SocketProtection protection, TrafficForwardingPolicy policy) throws IOException {

        return open(protection, policy, NetworkLimits.TCP_IDLE_TIMEOUT_MS);
    }

    public static LocalSocksServer open(SocketProtection protection, TrafficForwardingPolicy policy, int idleTimeout) throws IOException {

        return open(protection, policy, idleTimeout, NetworkLimits.UDP_ASSOCIATION_IDLE_TIMEOUT_MS,
            NetworkLimits.DNS_TCP_WRITE_TIMEOUT_MS);
    }

    public static LocalSocksServer open(SocketProtection protection, TrafficForwardingPolicy policy,
            int tcpIdleTimeout, int udpIdleTimeout, int dnsWriteTimeout) throws IOException {

        LocalSocksServer proxy = new LocalSocksServer(protection, policy, tcpIdleTimeout, udpIdleTimeout, dnsWriteTimeout);

        try {
            proxy.startProxy();
            return proxy;
        } catch (IOException | RuntimeException | LinkageError startupFailure) {
            try {
                proxy.close();
            } catch (IOException cleanupFailure) {
                startupFailure.addSuppressed(cleanupFailure);
            }
            throw startupFailure;
        }
    }

    public static LocalSocksServer open() throws IOException {
        return open(new LoopbackProtection(), policy("", ""));
    }
}
