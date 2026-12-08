package com.chads.localvpn.forward;

import java.net.Socket;
import java.net.DatagramSocket;

public interface SocketProtection {
    boolean protect(Socket socket);
    boolean protect(DatagramSocket socket);
}
