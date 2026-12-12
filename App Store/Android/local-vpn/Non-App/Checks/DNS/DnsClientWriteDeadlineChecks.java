package checks.dns;

import checks.support.ProxyFixture;
import checks.support.LoopbackProtection;
import java.util.concurrent.atomic.AtomicInteger;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.SocksDnsOverTcpSession;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DnsClientWriteDeadlineChecks {

    private DnsClientWriteDeadlineChecks() {}

    public static void stalledClientWriteIsCanceled() throws Exception {

        CountDownLatch writeEntered = new CountDownLatch(1);
        CountDownLatch clientClosed = new CountDownLatch(1);
        AtomicBoolean physicallyClosed = new AtomicBoolean();
        Socket clientSocket = new Socket() {
            @Override
            public synchronized void close() {

                physicallyClosed.set(true);
                clientClosed.countDown();
            }

            @Override
            public boolean isClosed() {

                return physicallyClosed.get();
            }
        };
        OutputStream stalledOutput = new OutputStream() {
            @Override
            public void write(int value) throws IOException {

                writeEntered.countDown();

                try {
                    if (!clientClosed.await(3, TimeUnit.SECONDS)) {
                        throw new IOException("Test guard expired before client cancellation");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException(interrupted);
                }

                throw new IOException("Owned client socket was closed");
            }
        };
        ByteArrayOutputStream queryFrame = new ByteArrayOutputStream();
        DataOutputStream queryWriter = new DataOutputStream(queryFrame);
        byte[] query = DnsQueryFixture.example();
        queryWriter.writeShort(query.length);
        queryWriter.write(query);
        CompletableFuture<Boolean> finished = new CompletableFuture<>();

        AtomicInteger repliesWritten = new AtomicInteger();
        AtomicInteger writeTimeouts = new AtomicInteger();

        try (TrafficForwardingPolicy policy = new TrafficForwardingPolicy("example.com", "", "127.0.0.1",
                new LoopbackProtection(), new TrafficForwardingPolicy.NetworkEventListener() {
                    @Override
                    public void recordNetworkEvent(String kind, String details) {}

                    @Override
                    public void recordDnsReplyWritten(int bytes) {

                        repliesWritten.incrementAndGet();
                    }

                    @Override
                    public void recordNetworkFailureOccurrence(com.chads.localvpn.forward.NetworkFailureReason reason) {

                        if (reason == com.chads.localvpn.forward.NetworkFailureReason.DNS_CLIENT_WRITE_TIMEOUT) {
                            writeTimeouts.incrementAndGet();
                        }
                    }
                })) {
            Thread worker = new Thread(() -> {
                try {
                    SocksDnsOverTcpSession.processDnsOverTcpSession(
                        new DataInputStream(new ByteArrayInputStream(queryFrame.toByteArray())),
                        new DataOutputStream(stalledOutput), policy, clientSocket, 120);
                    finished.complete(false);
                } catch (SocketTimeoutException expectedDeadline) {
                    finished.complete(true);
                } catch (IOException wrongFailure) {
                    finished.completeExceptionally(wrongFailure);
                }
            }, "test-stalled-dns-client-write");
            worker.setDaemon(true);
            worker.start();

            try {
                TestExpectations.require(writeEntered.await(1, TimeUnit.SECONDS), "Client response write entered");

                try {
                    TestExpectations.require(finished.get(900, TimeUnit.MILLISECONDS), "Stalled DNS write reports a timeout");
                } catch (TimeoutException missingDeadline) {
                    throw new AssertionError("DNS client write remained blocked beyond its operation budget", missingDeadline);
                }

                TestExpectations.require(physicallyClosed.get(), "Deadline requests owned client closure");
                TestExpectations.equal(0, repliesWritten.get(), "Timed out client reply is not reported as written");
                TestExpectations.equal(1, writeTimeouts.get(), "One write timeout despite close-related IOException");
            } finally {
                clientSocket.close();
                worker.join(2000);
                TestExpectations.require(!worker.isAlive(), "DNS client write worker reclaimed");
            }
        }
    }

    public static void main(String[] arguments) throws Exception {

        stalledClientWriteIsCanceled();
        System.out.println("PASS Stalled client DNS write is canceled");
    }
}
