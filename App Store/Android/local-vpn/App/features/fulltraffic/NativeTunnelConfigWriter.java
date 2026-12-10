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
        String nativeTunnelConfigurationYaml = "tunnel:\n  mtu: " + NetworkLimits.TUN_MTU + "\n  ipv4: 10.77.0.1\n  ipv6: 'fd77::1'\nsocks5:\n  port: "
            + localSocksServer.getProxyListeningPort() + "\n  address: 127.0.0.1\n  udp: udp\n  username: localvpn\n  password: '"
            + localSocksServer.getProxyAuthenticationPassword() + "'\nmisc:\n  max-session-count: " + NetworkLimits.NATIVE_SESSION_LIMIT
            + "\n  connect-timeout: " + NetworkLimits.TCP_CONNECT_TIMEOUT_MS
            + "\n  tcp-read-write-timeout: " + NetworkLimits.TCP_IDLE_TIMEOUT_MS
            + "\n  udp-read-write-timeout: " + NetworkLimits.NATIVE_UDP_IDLE_TIMEOUT_MS + "\n";
        try (FileOutputStream configurationFileOutput = new FileOutputStream(nativeConfigurationFile)) {
            configurationFileOutput.write(nativeTunnelConfigurationYaml.getBytes(StandardCharsets.UTF_8));
        }
    }
}
