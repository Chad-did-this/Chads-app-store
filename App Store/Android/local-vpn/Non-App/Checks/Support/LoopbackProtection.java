package checks.support;

import com.chads.localvpn.core.resources.SocketProtection;
import java.net.DatagramSocket;
import java.net.Socket;

public final class LoopbackProtection implements SocketProtection {
    public boolean protect(Socket socket) {
        return true;
    }

    public boolean protect(DatagramSocket socket) {
        return true;
    }
}
