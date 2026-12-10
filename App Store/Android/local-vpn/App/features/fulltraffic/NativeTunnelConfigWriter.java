package com.chads.localvpn.vpn;

import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.forward.LocalSocksServer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class NativeTunnelConfigWriter {

    private NativeTunnelConfigWriter() {}

    static void writeNativeTunnelConfigurationFile(File nativeConfigurationFile, LocalSocksServer localSocksServer) throws IOException {

        String nativeTunnelConfigurationYaml = createTunnelAddressConfiguration()
            + createLocalSocksProxyConfiguration(localSocksServer)
            + createNativeNetworkLimitConfiguration();

        try (FileOutputStream configurationFileOutput = new FileOutputStream(nativeConfigurationFile)) {
            configurationFileOutput.write(nativeTunnelConfigurationYaml.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String createTunnelAddressConfiguration() {

        return "tunnel:\n"
            + "  mtu: " + NetworkLimits.VPN_INTERFACE_MAXIMUM_TRANSMISSION_UNIT_BYTES + "\n"
            + "  ipv4: " + VpnVirtualNetworkAddresses.VPN_IPV4_ADDRESS + "\n"
            + "  ipv6: '" + VpnVirtualNetworkAddresses.VPN_IPV6_ADDRESS + "'\n";
    }

    private static String createLocalSocksProxyConfiguration(LocalSocksServer localSocksServer) {

        return "socks5:\n"
            + "  port: " + localSocksServer.getProxyListeningPort() + "\n"
            + "  address: 127.0.0.1\n"
            + "  udp: udp\n"
            + "  username: localvpn\n"
            + "  password: '" + localSocksServer.getProxyAuthenticationPassword() + "'\n";
    }

    private static String createNativeNetworkLimitConfiguration() {

        return "misc:\n"
            + "  max-session-count: " + NetworkLimits.NATIVE_SESSION_LIMIT + "\n"
            + "  connect-timeout: " + NetworkLimits.TCP_CONNECT_TIMEOUT_MS + "\n"
            + "  tcp-read-write-timeout: " + NetworkLimits.TCP_IDLE_TIMEOUT_MS + "\n"
            + "  udp-read-write-timeout: " + NetworkLimits.NATIVE_UDP_IDLE_TIMEOUT_MS + "\n";
    }
}
