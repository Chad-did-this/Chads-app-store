package checks.proxy;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.core.concurrency.SocketReadDeadline;
import com.chads.localvpn.forward.SocksDnsOverTcpSession;
import com.chads.localvpn.forward.TrafficForwardingPolicy;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

public final class SocketReadDeadlineChecks {

    private SocketReadDeadlineChecks() {}

    private static Thread sendSlowBytes(Socket writer, byte[] bytes) {

        Thread sending = new Thread(() -> {
            try {
                for (byte value : bytes) {
                    writer.getOutputStream().write(value);
                    writer.getOutputStream().flush();
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(40));
                }
            } catch (IOException closedByDeadline) {
            }
        });

        sending.setDaemon(true);
        sending.start();
        return sending;
    }

    public static void trickleCannotExtendHandshakeReads() throws Exception {

        try (ServerSocket listener = new ServerSocket(0, 1, ProxyFixture.loopback());
             Socket client = new Socket(ProxyFixture.loopback(), listener.getLocalPort());
             Socket accepted = listener.accept()) {

            accepted.setSoTimeout(2000);
            Thread writer = sendSlowBytes(client, new byte[20]);
            long started = System.nanoTime();
            boolean expired = false;

            try {
                SocketReadDeadline deadlineInput = new SocketReadDeadline(accepted.getInputStream(), accepted, 150);
                new DataInputStream(deadlineInput).readFully(new byte[20]);
            } catch (SocketTimeoutException expected) {
                expired = true;
            } finally {
                accepted.close();
                writer.join(2000);
            }

            TestExpectations.require(expired, "Trickled bytes cannot restart the absolute handshake budget");
            TestExpectations.require(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2), "Read ends within deadline guard");
        }
    }

    public static void completedDeadlineDoesNotLimitActiveTraffic() throws Exception {

        try (ServerSocket listener = new ServerSocket(0, 1, ProxyFixture.loopback());
             Socket client = new Socket(ProxyFixture.loopback(), listener.getLocalPort());
             Socket accepted = listener.accept()) {

            accepted.setSoTimeout(2000);
            SocketReadDeadline input = new SocketReadDeadline(accepted.getInputStream(), accepted, 80);
            client.getOutputStream().write(7);
            TestExpectations.equal(7, input.read(), "Handshake byte");
            input.finishReadDeadline();
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(120));
            client.getOutputStream().write(9);
            TestExpectations.equal(9, input.read(), "Completed handshake leaves ordinary stream usable");
            TestExpectations.equal(2000, accepted.getSoTimeout(), "Previous idle timeout restored");
        }
    }

    public static void trickleCannotExtendDnsFrame() throws Exception {

        try (ServerSocket listener = new ServerSocket(0, 1, ProxyFixture.loopback());
             Socket client = new Socket(ProxyFixture.loopback(), listener.getLocalPort());
             Socket accepted = listener.accept();
             TrafficForwardingPolicy policy = ProxyFixture.policy("", "")) {

            accepted.setSoTimeout(2000);
            byte[] slowFrame = new byte[40];
            slowFrame[1] = 38;
            Thread writer = sendSlowBytes(client, slowFrame);
            boolean expired = false;

            try {
                SocksDnsOverTcpSession.processDnsOverTcpSession(new DataInputStream(accepted.getInputStream()),
                    new DataOutputStream(accepted.getOutputStream()), policy, accepted, 150);
            } catch (SocketTimeoutException expected) {
                expired = true;
            } finally {
                accepted.close();
                writer.join(2000);
            }

            TestExpectations.require(expired, "A partial DNS frame cannot extend its whole-frame read deadline");
        }
    }
}
