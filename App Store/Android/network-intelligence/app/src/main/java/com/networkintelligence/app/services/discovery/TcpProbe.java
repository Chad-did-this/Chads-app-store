package com.networkintelligence.app.services.discovery;

import java.net.*;
import java.io.IOException;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import com.networkintelligence.app.devices.model.Device;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;

public final class TcpProbe {
    static final int[] PORTS = {80, 443, 22, 53, 445, 631, 8080};

    public static Device probe(WifiSnapshot wifi, long ip, BooleanSupplier cancelled) throws IOException {
        Device d = new Device(NetworkScope.format(ip));
        InetAddress address = InetAddress.getByAddress(NetworkScope.bytes(ip));
        if (d.ip.equals(wifi.gateway)) d.role = "Configured gateway";
        for (int port : PORTS) {
            if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted() || !wifi.current()) break;
            try (Socket socket = wifi.network.getSocketFactory().createSocket()) {
                socket.connect(new InetSocketAddress(address, port), 220);
                d.open.add(port);
                d.responded = true;
            } catch (ConnectException e) {
                String message = e.getMessage();
                if (message != null && (message.contains("ECONNREFUSED") || message.toLowerCase(Locale.ROOT).contains("refused"))) d.responded = true;
            } catch (IOException ignored) { }
        }
        return d;
    }

}
