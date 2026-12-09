package checks.dns;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class DnsReplyFixture implements AutoCloseable {
    private final DatagramSocket socket;
    private final Thread worker;
    private final CompletableFuture<Void> completion = new CompletableFuture<>();
    private final boolean mismatchedType;

    public DnsReplyFixture(boolean mismatchedType) throws IOException {
        this.mismatchedType = mismatchedType;
        socket = new DatagramSocket(0, ProxyFixture.loopback());
        socket.setSoTimeout(4000);
        worker = new Thread(this::reply, "test-dns-response");
        worker.setDaemon(true);
        worker.start();
    }

    public int port() { return socket.getLocalPort(); }

    private void reply() {
        try {
            DatagramPacket request = new DatagramPacket(new byte[4096], 4096);
            socket.receive(request);
            byte[] response = Arrays.copyOf(request.getData(), request.getLength());
            response[2] = (byte) 0x81;
            response[3] = (byte) 0x80;

            if (mismatchedType) {
                response[response.length - 3] = 28;
            }

            socket.send(new DatagramPacket(response, response.length, request.getSocketAddress()));
            completion.complete(null);
        } catch (Exception error) {
            completion.completeExceptionally(error);
        }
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
            throw new IOException("Interrupted waiting for DNS fixture", error);
        }
        TestExpectations.require(!worker.isAlive(), "DNS fixture worker must terminate");
    }
}
