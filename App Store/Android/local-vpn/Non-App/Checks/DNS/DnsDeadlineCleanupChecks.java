package checks.dns;

import checks.support.TestExpectations;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import com.chads.localvpn.dns.DnsQueryDeadline;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class DnsDeadlineCleanupChecks {

    private DnsDeadlineCleanupChecks() {}

    public static void blockedCleanupCannotDelayOtherDeadlines() throws Exception {

        CountDownLatch firstCloseEntered = new CountDownLatch(1);
        CountDownLatch releaseFirstClose = new CountDownLatch(1);
        CountDownLatch secondClosed = new CountDownLatch(1);
        SessionResourceRegistry first = new SessionResourceRegistry();
        SessionResourceRegistry second = new SessionResourceRegistry();
        first.registerOwnedSessionResource(() -> {
            firstCloseEntered.countDown();
            try {
                if (!releaseFirstClose.await(3, TimeUnit.SECONDS)) {
                    throw new IOException("Cleanup test barrier expired");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            }
        });
        second.registerOwnedSessionResource(secondClosed::countDown);

        try (DnsQueryDeadline firstDeadline = new DnsQueryDeadline(30, first)) {
            try {
                TestExpectations.require(firstCloseEntered.await(1, TimeUnit.SECONDS), "First DNS cleanup entered");

                try (DnsQueryDeadline secondDeadline = new DnsQueryDeadline(30, second)) {
                    TestExpectations.require(secondClosed.await(400, TimeUnit.MILLISECONDS),
                        "Blocked DNS cleanup must not occupy the shared deadline thread");
                }
            } finally {
                releaseFirstClose.countDown();
                first.close();
                second.close();
            }
        }
    }

    public static void main(String[] arguments) throws Exception {

        blockedCleanupCannotDelayOtherDeadlines();
        System.out.println("PASS Independent DNS deadline cleanup");
    }
}
