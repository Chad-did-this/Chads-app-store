package checks.support;

import com.chads.localvpn.core.resources.SocketProtection;
import java.net.DatagramSocket;
import java.net.Socket;

public final class LoopbackProtection implements SocketProtection {
    public boolean protectSocketFromVpnRouting(Socket socket) {
        return true;
    }

    public boolean protectSocketFromVpnRouting(DatagramSocket socket) {
        return true;
    }
}
