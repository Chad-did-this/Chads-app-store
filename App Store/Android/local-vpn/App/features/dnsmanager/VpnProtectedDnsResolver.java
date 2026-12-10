package com.chads.localvpn.dns;

import android.net.VpnService;
import com.chads.localvpn.core.resources.SocketProtection;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;

public final class VpnProtectedDnsResolver implements AutoCloseable {
    private final UpstreamDnsTransport transport;

    public VpnProtectedDnsResolver(VpnService service, String address) throws IOException {
        transport = new UpstreamDnsTransport(address, new SocketProtection() {
            public boolean protect(Socket socket) {

                return service.protect(socket);
            }
            public boolean protect(DatagramSocket socket) {

                return service.protect(socket);
            }
        });
    }

    public byte[] resolve(byte[] query) throws IOException {

        return transport.resolve(query);
    }
    public void close() throws IOException { transport.close(); }
}
