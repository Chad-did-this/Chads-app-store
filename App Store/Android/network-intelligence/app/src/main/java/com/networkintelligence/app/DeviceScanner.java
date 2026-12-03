package com.networkintelligence.app;

import java.net.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

final class DeviceScanner {
    static final int[] PORTS = {80, 443, 22, 53, 445, 631, 8080};
    static final class Device {
        final String ip;
        final List<Integer> open = new ArrayList<>();
        boolean responded;
        String role = "Discovered endpoint";
        Device(String ip) { this.ip = ip; }
        String description() { return role + "\n" + ip + "\n" + (open.isEmpty() ? "No tested TCP ports confirmed open" : "Open TCP ports: " + open); }
    }


    static List<Device> scan(WifiSnapshot wifi, BooleanSupplier cancelled, Consumer<Integer> progress) throws InterruptedException {
        List<Long> targets = NetworkScope.targets(wifi.own, wifi.prefix);
        ExecutorService pool = Executors.newFixedThreadPool(12);
        CompletionService<Device> completion = new ExecutorCompletionService<>(pool);
        List<Device> found = new ArrayList<>();
        try {
            for (long ip : targets) completion.submit(() -> probe(wifi, ip, cancelled));
            for (int i = 0; i < targets.size(); i++) {
                if (cancelled.getAsBoolean() || !wifi.current()) throw new InterruptedException("Scan cancelled or Wi-Fi changed");
                Future<Device> future = completion.poll(2, TimeUnit.SECONDS);
                if (future == null) { i--; continue; }
                try { Device d = future.get(); if (d.responded) found.add(d); } catch (ExecutionException ignored) { }
                progress.accept((i + 1) * 100 / targets.size());
            }
        } finally { pool.shutdownNow(); }
        found.sort(Comparator.comparingLong(d -> { try { return NetworkScope.number(InetAddress.getByName(d.ip).getAddress()); } catch (Exception e) { return 0; } }));
        return found;
    }


    private static Device probe(WifiSnapshot wifi, long ip, BooleanSupplier cancelled) throws IOException {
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
