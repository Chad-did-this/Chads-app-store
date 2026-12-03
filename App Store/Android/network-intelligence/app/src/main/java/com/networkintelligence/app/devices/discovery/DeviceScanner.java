package com.networkintelligence.app.devices.discovery;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import com.networkintelligence.app.devices.model.Device;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;
import com.networkintelligence.app.services.discovery.TcpProbe;

public final class DeviceScanner {
    public static List<Device> scan(WifiSnapshot wifi, BooleanSupplier cancelled, Consumer<Integer> progress) throws InterruptedException {
        List<Long> targets = NetworkScope.targets(wifi.own, wifi.prefix);
        ExecutorService pool = Executors.newFixedThreadPool(12);
        CompletionService<Device> completion = new ExecutorCompletionService<>(pool);
        List<Device> found = new ArrayList<>();
        try {
            for (long ip : targets) completion.submit(() -> TcpProbe.probe(wifi, ip, cancelled));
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
}
