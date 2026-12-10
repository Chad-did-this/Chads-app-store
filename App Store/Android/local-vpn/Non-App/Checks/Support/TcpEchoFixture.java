package checks.support;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class TcpEchoFixture implements AutoCloseable {
    private final ServerSocket listener;
    private final Thread worker;
    private final CompletableFuture<Integer> acceptedPort = new CompletableFuture<>();
    private final CompletableFuture<Void> completion = new CompletableFuture<>();

    public TcpEchoFixture() throws IOException {
        listener = new ServerSocket(0, 1, ProxyFixture.loopback());
        listener.setSoTimeout(4000);
        worker = new Thread(this::echo, "test-tcp-echo");
        worker.setDaemon(true);
        worker.start();
    }

    private void echo() {
        try (Socket peer = listener.accept()) {
            peer.setSoTimeout(4000);
            acceptedPort.complete(peer.getPort());
            byte[] payload = peer.getInputStream().readNBytes(4);
            peer.getOutputStream().write(payload);
            peer.shutdownOutput();
            completion.complete(null);
        } catch (Exception error) {
            acceptedPort.completeExceptionally(error);
            completion.completeExceptionally(error);
        }
    }

    public int port() {
        return listener.getLocalPort();
    }

    public int upstreamBoundPort() throws Exception {
        return acceptedPort.get(5, TimeUnit.SECONDS);
    }

    public void awaitCompletion() throws Exception {
        completion.get(5, TimeUnit.SECONDS);
    }

    public void close() throws IOException {
        listener.close();
        try {
            worker.join(5000);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted waiting for TCP fixture", error);
        }
        TestExpectations.require(!worker.isAlive(), "TCP fixture worker must terminate");
    }
}
