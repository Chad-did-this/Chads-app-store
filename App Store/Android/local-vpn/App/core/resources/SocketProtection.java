package com.chads.localvpn.core.resources;

import java.net.Socket;
import java.net.DatagramSocket;

public interface SocketProtection {
    boolean protect(Socket socket);
    boolean protect(DatagramSocket socket);
}
