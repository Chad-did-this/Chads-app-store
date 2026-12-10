package com.chads.localvpn.core.resources;

import java.net.Socket;
import java.net.DatagramSocket;

public interface SocketProtection {

    boolean protectSocketFromVpnRouting(Socket socket);
    boolean protectSocketFromVpnRouting(DatagramSocket socket);
}
