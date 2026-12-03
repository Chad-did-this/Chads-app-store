package com.networkintelligence.app.devicediscovery;

import com.networkintelligence.app.networkconnection.NetworkConnection;
import com.networkintelligence.app.backgroundtasks.CancellationToken;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

public final class DeviceScanner {
    private static final int[] TESTED_PORTS = {80, 443, 22, 53, 445, 631, 8080};
    private static final int WORKER_COUNT = 12;
    private static final int CONNECTION_TIMEOUT_MS = 220;


    private DeviceScanner() {
    }


    public static List<DiscoveredDevice> scan(
        NetworkConnection connection,
        CancellationToken cancellation,
        IntConsumer reportProgress
    ) throws IOException, InterruptedException {
        connection.requireCurrent(cancellation);

        List<Long> targets = Ipv4ScanScope.targets(
            connection.ipv4Address(), connection.prefixLength()
        );

        if (targets.isEmpty()) {
            throw new IOException("No supported private IPv4 scan range.");
        }

        ExecutorService probeWorkers = Executors.newFixedThreadPool(WORKER_COUNT);
        CompletionService<DiscoveredDevice> completedProbes =
            new ExecutorCompletionService<>(probeWorkers);
        List<DiscoveredDevice> devices = new ArrayList<>();

        try (CancellationToken.Registration registration =
            cancellation.register(probeWorkers::shutdownNow)) {
            for (long address : targets) {
                connection.requireCurrent(cancellation);
                completedProbes.submit(() -> probe(connection, address, cancellation));
            }

            int completedCount = 0;

            while (completedCount < targets.size()) {
                connection.requireCurrent(cancellation);
                Future<DiscoveredDevice> completed = completedProbes.poll(
                    100, TimeUnit.MILLISECONDS
                );

                if (completed == null) {
                    continue;
                }

                DiscoveredDevice device = getProbeResult(completed);

                if (device != null) {
                    devices.add(device);
                }

                completedCount++;
                reportProgress.accept(completedCount * 100 / targets.size());
            }

            connection.requireCurrent(cancellation);
        } finally {
            probeWorkers.shutdownNow();
        }

        devices.sort(Comparator.comparingLong(device -> device.numericAddress));
        return devices;
    }


    private static DiscoveredDevice getProbeResult(Future<DiscoveredDevice> completed)
        throws IOException, InterruptedException {
        try {
            return completed.get();
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();

            if (cause instanceof IOException) {
                throw (IOException) cause;
            }

            throw new IOException("A device probe failed.", cause);
        }
    }


    private static DiscoveredDevice probe(
        NetworkConnection connection,
        long numericAddress,
        CancellationToken cancellation
    ) throws IOException {
        InetAddress address = InetAddress.getByAddress(Ipv4ScanScope.toBytes(numericAddress));
        List<Integer> openPorts = new ArrayList<>();
        boolean responded = false;

        for (int port : TESTED_PORTS) {
            connection.requireCurrent(cancellation);

            try (Socket socket = connection.createSocket();
                 CancellationToken.Registration registration = cancellation.register(
                     () -> closeSocket(socket)
                 )) {
                connection.requireCurrent(cancellation);
                socket.connect(new InetSocketAddress(address, port), CONNECTION_TIMEOUT_MS);
                openPorts.add(port);
                responded = true;
            } catch (ConnectException failure) {
                String message = failure.getMessage();

                if (message != null && message.toLowerCase(Locale.ROOT).contains("refused")) {
                    responded = true;
                }
            } catch (IOException ignored) {
            }

            connection.requireCurrent(cancellation);
        }

        if (!responded) {
            return null;
        }

        String ipAddress = Ipv4ScanScope.format(numericAddress);
        String role = ipAddress.equals(connection.gatewayAddress())
            ? "Configured gateway"
            : "Responding endpoint";

        return new DiscoveredDevice(numericAddress, openPorts, role);
    }


    private static void closeSocket(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}
