package com.networkintelligence.app.navigation;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import com.networkintelligence.app.shared.ui.PageView;
import static com.networkintelligence.app.shared.ui.PageView.*;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import com.networkintelligence.app.networkconfiguration.subnet.NetworkScope;
import com.networkintelligence.app.devices.model.Device;
import com.networkintelligence.app.devices.discovery.DeviceScanner;
import com.networkintelligence.app.internet.diagnostics.InternetDiagnostics;
import com.networkintelligence.app.networkactivity.monitor.NetworkWatch;
import com.networkintelligence.app.devices.ui.DevicesPage;
import com.networkintelligence.app.map.ui.MapPage;
import com.networkintelligence.app.security.ui.SecurityPage;
import com.networkintelligence.app.nearbywifi.ui.NearbyWifiPage;
import com.networkintelligence.app.internet.ui.InternetPage;
import com.networkintelligence.app.wifi.ui.OverviewPage;

public final class MainActivity extends Activity {
    private final PageView view = new PageView(this);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicInteger generation = new AtomicInteger();
    private LinearLayout body;
    private TextView status;
    private WifiSnapshot snapshot;
    private List<Device> devices = new ArrayList<>();
    private String internet = "Not tested. External diagnostics are optional.";
    private String currentPage = "Overview";
    private boolean scanned, scanning, testing;
    private final NetworkWatch networkWatch = new NetworkWatch(this::checkNetwork);

    private void checkNetwork() {
        if (snapshot != null && !snapshot.current()) {
            generation.incrementAndGet(); snapshot = null; devices.clear(); scanned = false; scanning = false; testing = false; internet = "Network changed. Run a fresh test.";
            status.setText("Wi-Fi changed — refresh to continue"); render();
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> { v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()); return insets; });
        TextView brand = view.label("NETWORK INTELLIGENCE", 23, INK); brand.setTypeface(null, Typeface.BOLD); brand.setPadding(view.dp(18),view.dp(16),view.dp(18),view.dp(4)); root.addView(brand);
        status = view.label("Local diagnostics • no server", 13, MINT); status.setPadding(view.dp(18),0,view.dp(18),view.dp(12)); root.addView(status);
        HorizontalScrollView navScroll = new HorizontalScrollView(this); navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout nav = new LinearLayout(this); nav.setPadding(view.dp(12),0,view.dp(12),view.dp(5));
        for (String page : new String[]{"Overview", "Devices", "Map", "Security", "Nearby Wi-Fi", "Internet"}) { Button b = view.button(page, () -> {currentPage = page; render();}); nav.addView(b); }
        navScroll.addView(nav); root.addView(navScroll);
        ScrollView scroll = new ScrollView(this); body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(view.dp(14),view.dp(10),view.dp(14),view.dp(20)); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        view.attach(body, status); setContentView(root); refresh(); networkWatch.start();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},1);
    }


    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) { super.onRequestPermissionsResult(request,permissions,results); if (request == 1) refresh(); }
    @Override protected void onStop() { super.onStop(); if (scanning || testing) { generation.incrementAndGet(); scanning = false; testing = false; status.setText("Diagnostics stopped in background"); } }
    @Override protected void onResume() { super.onResume(); if (body != null) render(); }
    @Override protected void onDestroy() { generation.incrementAndGet(); networkWatch.stop(); worker.shutdownNow(); super.onDestroy(); }


    private void refresh() {
        generation.incrementAndGet(); scanning = false; testing = false; scanned = false; devices = new ArrayList<>(); internet = "Not tested.";
        try { snapshot = new WifiSnapshot(this); status.setText("Connected Wi-Fi • diagnostics ready"); }
        catch (Exception e) { snapshot = null; status.setText(e.getMessage() == null ? "Wi-Fi unavailable" : e.getMessage()); }
        render();
    }


    private void render() {
        body.removeAllViews();
        if (snapshot == null) { view.section("Wi-Fi unavailable", "Connect directly to your own Wi-Fi network. Mobile-only and VPN connections are excluded."); body.addView(view.button("Refresh connection", this::refresh)); return; }
        switch (currentPage) {
            case "Devices": DevicesPage.render(view, snapshot, devices, scanned, scanning, this::scanButton); break;
            case "Map": MapPage.render(view, snapshot, devices, this::scanButton); break;
            case "Security": SecurityPage.render(view, snapshot, devices, scanned, this::scanButton); break;
            case "Nearby Wi-Fi": NearbyWifiPage.render(view, snapshot); break;
            case "Internet": InternetPage.render(view, internet, testing, scanning, this::startInternet); break;
            default: OverviewPage.render(view, snapshot, this::refresh, this::scanButton); break;
        }
    }


    private void scanButton() {
        if (scanning) body.addView(view.button("Cancel scan", () -> { generation.incrementAndGet(); scanning = false; status.setText("Scan cancelled"); render(); }));
        else body.addView(view.button("Scan my Wi-Fi", () -> new AlertDialog.Builder(this).setTitle("Scan this private network?").setMessage("Use only on a network you own or have permission to inspect. Checks up to 255 local IPv4 addresses and seven common TCP services, without sending application commands.").setNegativeButton("Cancel",null).setPositiveButton("Scan", (d,w) -> startScan()).show()));
    }


    private void startScan() {
        if (scanning || testing || snapshot == null) return;
        WifiSnapshot captured = snapshot;
        if (NetworkScope.targets(captured.own, captured.prefix).isEmpty()) { status.setText("No supported private IPv4 scan range"); return; }
        final int ticket = generation.incrementAndGet(); scanning = true; scanned = false; devices.clear(); status.setText("Scanning authorized local Wi-Fi…"); render();
        worker.submit(() -> {
            try {
                List<Device> found = DeviceScanner.scan(captured, () -> ticket != generation.get(), p -> { if (p % 5 == 0 || p == 100) runOnUiThread(() -> { if (ticket == generation.get()) status.setText("Scanning… " + p + "%"); }); });
                runOnUiThread(() -> { if (ticket == generation.get() && captured.current()) { devices = found; scanned = true; scanning = false; status.setText(found.size() + " responding endpoints found"); render(); } });
            } catch (Exception e) { runOnUiThread(() -> { if (ticket == generation.get()) { scanning = false; status.setText("Scan stopped or unavailable"); render(); } }); }
        });
    }


    private void startInternet() {
        WifiSnapshot captured = snapshot; final int ticket = generation.incrementAndGet(); testing = true; internet = "Testing…"; render();
        worker.submit(() -> { String answer; try { answer = InternetDiagnostics.inspect(captured); } catch (Exception e) { answer = "Internet diagnostics unavailable."; } final String result = answer;
            runOnUiThread(() -> { if (ticket == generation.get() && captured.current()) { testing = false; internet = result; render(); } }); });
    }
}
