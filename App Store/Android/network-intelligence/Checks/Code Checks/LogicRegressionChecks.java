package com.networkintelligence.checks;

import com.networkintelligence.app.networkconnection.NetworkChangedException;
import com.networkintelligence.app.networkconnection.NetworkConnection;
import com.networkintelligence.app.networkconnection.WifiDetailsFormatter;
import com.networkintelligence.app.devicediscovery.DeviceScanner;
import com.networkintelligence.app.devicediscovery.DiscoveredDevice;
import com.networkintelligence.app.devicediscovery.Ipv4ScanScope;
import com.networkintelligence.app.internetdiagnostics.ResponseReader;
import com.networkintelligence.app.backgroundtasks.CancellationToken;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.HttpsURLConnection;

public final class LogicRegressionChecks {
    private static int assertions;


    public static void main(String[] arguments) throws Exception {
        checkAddressBoundaries();
        checkSubnetLimits();
        checkWifiLabels();
        checkCancellation();
        checkResponseLimits();
        checkDeviceDiscovery();
        checkBlockedProbeCancellation();
        System.out.println(assertions + " logic assertions passed.");
    }


    private static void checkAddressBoundaries() throws Exception {
        long address = 0xc0a80119L;
        require(Ipv4ScanScope.format(address).equals("192.168.1.25"), "IPv4 text");
        require(Ipv4ScanScope.toNumber(Ipv4ScanScope.toBytes(address)) == address, "IPv4 round trip");

        for (long privateAddress : new long[] {
            0x0a000000L, 0x0affffffL, 0xac100000L, 0xac1fffffL, 0xc0a80000L, 0xc0a8ffffL
        }) {
            require(Ipv4ScanScope.isPrivateAddress(privateAddress), "Private range boundary");
        }

        for (long excludedAddress : new long[] {
            -1, 0, 0x09ffffffL, 0x0b000000L, 0xac0fffffL, 0xac200000L,
            0xc0a7ffffL, 0xc0a90000L, 0x7f000001L, 0xa9fe0001L, 0x1c0a80119L
        }) {
            require(!Ipv4ScanScope.isPrivateAddress(excludedAddress), "Excluded address boundary");
        }

        expect(IllegalArgumentException.class, () -> Ipv4ScanScope.toNumber(new byte[16]));
        expect(IllegalArgumentException.class, () -> Ipv4ScanScope.toBytes(-1));
        expect(IllegalArgumentException.class, () -> Ipv4ScanScope.format(0x100000000L));
    }


    private static void checkSubnetLimits() {
        long ownAddress = 0xc0a80119L;
        require(Ipv4ScanScope.targets(ownAddress, 24).size() == 253, "/24 host count");
        require(Ipv4ScanScope.targets(ownAddress, 28).size() == 13, "/28 host count");
        require(Ipv4ScanScope.targets(0xc0a80101L, 30).equals(List.of(0xc0a80102L)), "/30 neighbor");
        require(Ipv4ScanScope.targets(ownAddress, 16).size() == 255, "Wide subnet work cap");
        require(Ipv4ScanScope.targets(ownAddress, 16).contains(0xc0a80100L), "Valid .0 host on /16");
        require(Ipv4ScanScope.targets(ownAddress, 16).contains(0xc0a801ffL), "Valid .255 host on /16");
        require(Ipv4ScanScope.targets(0xc0a80100L, 24).isEmpty(), "Reject network as own address");
        require(Ipv4ScanScope.targets(0xc0a801ffL, 24).isEmpty(), "Reject broadcast as own address");
        require(Ipv4ScanScope.targets(0x08080808L, 24).isEmpty(), "Reject public scan");

        for (int invalidPrefix : new int[] {-1, 0, 31, 32, 33}) {
            require(Ipv4ScanScope.targets(ownAddress, invalidPrefix).isEmpty(), "Unsupported prefix");
        }

        for (long own : new long[] {0x0a2a0119L, 0xac100119L, 0xac1f0119L, 0xc0a80119L}) {
            for (int prefix = 1; prefix <= 30; prefix++) {
                List<Long> targets = Ipv4ScanScope.targets(own, prefix);
                long mask = (0xffffffffL << (32 - prefix)) & 0xffffffffL;
                long network = own & mask;
                long broadcast = network | (~mask & 0xffffffffL);
                boolean allInScope = true;

                for (long target : targets) {
                    allInScope &= target != own && target != network && target != broadcast
                        && (target & mask) == network && (target >>> 8) == (own >>> 8)
                        && Ipv4ScanScope.isPrivateAddress(target);
                }

                require(allInScope, "Private connected subnet only");
                require(targets.size() <= 255, "Bounded scan size");
                require(new HashSet<>(targets).size() == targets.size(), "No duplicate targets");
            }
        }
    }


    private static void checkWifiLabels() {
        require(WifiDetailsFormatter.visibleSsid("\"Home\"").equals("Home"), "Quoted SSID");
        require(WifiDetailsFormatter.visibleSsid("<unknown ssid>").startsWith("Unavailable"), "Redacted SSID");
        require(WifiDetailsFormatter.visibleBssid("02:00:00:00:00:00").startsWith("Unavailable"), "Redacted BSSID");
        require(WifiDetailsFormatter.channelForFrequency(2412) == 1, "2.4 GHz channel");
        require(WifiDetailsFormatter.channelForFrequency(2484) == 14, "Channel 14");
        require(WifiDetailsFormatter.channelForFrequency(5180) == 36, "5 GHz channel");
        require(WifiDetailsFormatter.channelForFrequency(5935) == 2, "6 GHz special channel");
        require(WifiDetailsFormatter.channelForFrequency(5955) == 1, "6 GHz channel 1");
        require(WifiDetailsFormatter.channelForFrequency(2413) == -1, "Reject off-grid frequency");
        require(WifiDetailsFormatter.channelForFrequency(-1) == -1, "Unknown frequency");
        require(WifiDetailsFormatter.wifiStandard(6).contains("802.11ax"), "Readable Wi-Fi standard");
        require(WifiDetailsFormatter.securityAssessment("Enhanced Open (OWE)").contains("without authenticating"), "OWE assessment");
        require(WifiDetailsFormatter.securityAssessment("WEP").startsWith("Weak"), "WEP assessment");
        require(WifiDetailsFormatter.securityAssessment("Unavailable").contains("cannot"), "Unknown assessment");
    }


    private static void checkCancellation() throws Exception {
        CancellationToken cancellation = new CancellationToken();
        AtomicInteger cleanups = new AtomicInteger();
        CancellationToken.Registration removed = cancellation.register(cleanups::incrementAndGet);
        removed.close();
        cancellation.register(cleanups::incrementAndGet);
        cancellation.register(() -> { throw new IllegalStateException("Cleanup failure"); });
        cancellation.register(cleanups::incrementAndGet);
        cancellation.cancel();
        cancellation.cancel();
        require(cleanups.get() == 2, "Cleanup once, removed hooks skipped, failures isolated");
        require(cancellation.isCancelled(), "Cancellation remembered");
        cancellation.register(cleanups::incrementAndGet);
        require(cleanups.get() == 3, "Late resource immediately closed");
        expect(InterruptedIOException.class, cancellation::throwIfCancelled);
    }


    private static void checkResponseLimits() throws Exception {
        CancellationToken cancellation = new CancellationToken();
        byte[] bytes = new byte[32];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        require(ResponseReader.readLimited(new ByteArrayInputStream(bytes), 32, deadline, cancellation, () -> { }).length == 32,
            "Exact response limit accepted");
        expect(IOException.class, () -> ResponseReader.readLimited(
            new ByteArrayInputStream(new byte[33]), 32, deadline, cancellation, () -> { }
        ));
        expect(EOFException.class, () -> ResponseReader.readExactly(
            new ByteArrayInputStream(new byte[31]), 32, deadline, cancellation, () -> { }
        ));
        expect(EOFException.class, () -> ResponseReader.readExactly(
            new ByteArrayInputStream(new byte[0]), 32, deadline, cancellation, () -> { }
        ));
        ByteArrayInputStream largerBody = new ByteArrayInputStream(new byte[64]);
        require(ResponseReader.readExactly(largerBody, 32, deadline, cancellation, () -> { }) == 32,
            "Requested byte count");
        require(largerBody.available() == 32, "Never download beyond requested body limit");
        expect(SocketTimeoutException.class, () -> ResponseReader.readExactly(
            new ByteArrayInputStream(bytes), 32, System.nanoTime() - 1, cancellation, () -> { }
        ));
        expect(NetworkChangedException.class, () -> ResponseReader.readExactly(
            new ByteArrayInputStream(bytes), 32, deadline, cancellation,
            () -> { throw new NetworkChangedException(); }
        ));

        CancellationToken cancelledDuringRead = new CancellationToken();
        InputStream cancellingStream = new ByteArrayInputStream(bytes) {
            @Override
            public synchronized int read(byte[] buffer, int offset, int length) {
                int read = super.read(buffer, offset, length);
                cancelledDuringRead.cancel();
                return read;
            }
        };
        expect(InterruptedIOException.class, () -> ResponseReader.readExactly(
            cancellingStream, 32, deadline, cancelledDuringRead, () -> { }
        ));
    }


    private static void checkDeviceDiscovery() throws Exception {
        FakeNetwork openNetwork = new FakeNetwork(ProbeBehavior.OPEN);
        AtomicInteger progress = new AtomicInteger();
        List<DiscoveredDevice> openDevices = DeviceScanner.scan(openNetwork, new CancellationToken(), progress::set);
        require(openDevices.size() == 1, "Responding host discovered");
        require(openDevices.get(0).openPorts.equals(List.of(80, 443, 22, 53, 445, 631, 8080)), "Tested TCP ports recorded");
        require(openDevices.get(0).role.equals("Configured gateway"), "Gateway role uses configuration");
        require(progress.get() == 100, "Scan completes progress");
        require(openNetwork.created.get() == openNetwork.closed.get(), "Probe sockets closed");

        FakeNetwork refusingNetwork = new FakeNetwork(ProbeBehavior.REFUSED);
        List<DiscoveredDevice> refusedDevices = DeviceScanner.scan(refusingNetwork, new CancellationToken(), ignored -> { });
        require(refusedDevices.size() == 1, "Connection refusal counts as response");
        require(refusedDevices.get(0).openPorts.isEmpty(), "Refusal never counts as open port");

        FakeNetwork silentNetwork = new FakeNetwork(ProbeBehavior.TIMEOUT);
        require(DeviceScanner.scan(silentNetwork, new CancellationToken(), ignored -> { }).isEmpty(), "Timeout is not discovery");

        FakeNetwork changedNetwork = new FakeNetwork(ProbeBehavior.CHANGE_NETWORK);
        expect(NetworkChangedException.class, () -> DeviceScanner.scan(changedNetwork, new CancellationToken(), ignored -> { }));
        CancellationToken cancelledBeforeScan = new CancellationToken();
        cancelledBeforeScan.cancel();
        FakeNetwork cancelledNetwork = new FakeNetwork(ProbeBehavior.OPEN);
        expect(InterruptedIOException.class, () -> DeviceScanner.scan(cancelledNetwork, cancelledBeforeScan, ignored -> { }));
        require(cancelledNetwork.created.get() == 0, "Cancelled scan opens no sockets");
    }


    private static void checkBlockedProbeCancellation() throws Exception {
        FakeNetwork network = new FakeNetwork(ProbeBehavior.BLOCK);
        CancellationToken cancellation = new CancellationToken();
        ExecutorService worker = Executors.newSingleThreadExecutor();

        try {
            Future<List<DiscoveredDevice>> result = worker.submit(
                () -> DeviceScanner.scan(network, cancellation, ignored -> { })
            );
            require(network.connectStarted.await(2, TimeUnit.SECONDS), "Probe actually started before cancellation");
            cancellation.cancel();

            try {
                result.get(2, TimeUnit.SECONDS);
                throw new AssertionError("Cancelled scan returned success.");
            } catch (ExecutionException failure) {
                require(failure.getCause() instanceof IOException, "Cancellation aborts scan");
            }

            require(network.created.get() == network.closed.get(), "Cancellation closes blocked socket");
        } finally {
            cancellation.cancel();
            worker.shutdownNow();
        }
    }


    private static void require(boolean condition, String message) {
        assertions++;

        if (!condition) {
            throw new AssertionError(message);
        }
    }


    private static void expect(Class<? extends Throwable> type, CheckedAction action) throws Exception {
        try {
            action.run();
        } catch (Throwable failure) {
            require(type.isInstance(failure), "Expected " + type.getSimpleName() + ", got " + failure);
            return;
        }

        throw new AssertionError("Expected " + type.getSimpleName());
    }


    private interface CheckedAction {
        void run() throws Exception;
    }


    private enum ProbeBehavior {
        OPEN, REFUSED, TIMEOUT, BLOCK, CHANGE_NETWORK
    }


    private static final class FakeNetwork implements NetworkConnection {
        private final ProbeBehavior behavior;
        private final AtomicInteger created = new AtomicInteger();
        private final AtomicInteger closed = new AtomicInteger();
        private final CountDownLatch connectStarted = new CountDownLatch(1);
        private volatile boolean current = true;


        private FakeNetwork(ProbeBehavior behavior) {
            this.behavior = behavior;
        }


        @Override
        public long ipv4Address() {
            return 0xc0a80101L;
        }


        @Override
        public int prefixLength() {
            return 30;
        }


        @Override
        public String gatewayAddress() {
            return "192.168.1.2";
        }


        @Override
        public boolean isCurrent() {
            return current;
        }


        @Override
        public Socket createSocket() {
            created.incrementAndGet();

            return new Socket() {
                private final CountDownLatch released = new CountDownLatch(1);
                private final AtomicBoolean socketClosed = new AtomicBoolean();


                @Override
                public void connect(SocketAddress endpoint, int timeout) throws IOException {
                    connectStarted.countDown();

                    switch (behavior) {
                        case REFUSED:
                            throw new ConnectException("ECONNREFUSED (Connection refused)");
                        case TIMEOUT:
                            throw new SocketTimeoutException("Timed out");
                        case CHANGE_NETWORK:
                            current = false;
                            break;
                        case BLOCK:
                            try {
                                if (!released.await(2, TimeUnit.SECONDS)) {
                                    throw new SocketTimeoutException("Socket was not closed on cancellation");
                                }
                            } catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                                throw new InterruptedIOException("Interrupted");
                            }

                            throw new IOException("Socket closed");
                        default:
                            break;
                    }
                }


                @Override
                public void close() {
                    if (socketClosed.compareAndSet(false, true)) {
                        closed.incrementAndGet();
                        released.countDown();
                    }
                }
            };
        }


        @Override
        public HttpsURLConnection openHttpsConnection(URL address) {
            throw new UnsupportedOperationException("Local discovery checks do not contact the internet.");
        }
    }
}
