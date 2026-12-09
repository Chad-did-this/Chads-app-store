package checks.support;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class UdpEchoFixture implements AutoCloseable {
    private final DatagramSocket socket;
    private final Thread worker;
    private final CompletableFuture<Void> completion = new CompletableFuture<>();

    public UdpEchoFixture() throws IOException {
        socket = new DatagramSocket(0, ProxyFixture.loopback());
        socket.setSoTimeout(4000);
        worker = new Thread(this::echo, "test-udp-echo");
        worker.setDaemon(true);
        worker.start();
    }

    private void echo() {
        try {
            DatagramPacket packet = new DatagramPacket(new byte[128], 128);
            socket.receive(packet);
            socket.send(packet);
            completion.complete(null);
        } catch (Exception error) {
            completion.completeExceptionally(error);
        }
    }

    public int port() {
        return socket.getLocalPort();
    }

    public void awaitCompletion() throws Exception {
        completion.get(5, TimeUnit.SECONDS);
    }

    public void close() throws IOException {
        socket.close();
        try {
            worker.join(5000);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted waiting for UDP fixture", error);
        }
        TestExpectations.require(!worker.isAlive(), "UDP fixture worker must terminate");
    }
}
