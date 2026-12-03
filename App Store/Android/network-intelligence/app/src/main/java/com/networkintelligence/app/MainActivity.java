package com.networkintelligence.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.ScanResult;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity {
    private static final int BG = 0xff101925, PANEL = 0xff1b2939, INK = 0xffedf5ff, MUTED = 0xffa8bbce, MINT = 0xff67e8be;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicInteger generation = new AtomicInteger();
    private LinearLayout body;
    private TextView status;
    private WifiSnapshot snapshot;
    private List<DeviceScanner.Device> devices = new ArrayList<>();
    private String internet = "Not tested. External diagnostics are optional.";
    private String currentPage = "Overview";
    private boolean scanned, scanning, testing;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable networkWatch = new Runnable() {
        public void run() {
            if (snapshot != null && !snapshot.current()) {
                generation.incrementAndGet(); snapshot = null; devices.clear(); scanned = false; scanning = false; testing = false; internet = "Network changed. Run a fresh test.";
                status.setText("Wi-Fi changed — refresh to continue"); render();
            }
            handler.postDelayed(this, 1500);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> { v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()); return insets; });
        TextView brand = label("NETWORK INTELLIGENCE", 23, INK); brand.setTypeface(null, Typeface.BOLD); brand.setPadding(dp(18),dp(16),dp(18),dp(4)); root.addView(brand);
        status = label("Local diagnostics • no server", 13, MINT); status.setPadding(dp(18),0,dp(18),dp(12)); root.addView(status);
        HorizontalScrollView navScroll = new HorizontalScrollView(this); navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout nav = new LinearLayout(this); nav.setPadding(dp(12),0,dp(12),dp(5));
        for (String page : new String[]{"Overview", "Devices", "Map", "Security", "Nearby Wi-Fi", "Internet"}) { Button b = button(page, () -> {currentPage = page; render();}); nav.addView(b); }
        navScroll.addView(nav); root.addView(navScroll);
        ScrollView scroll = new ScrollView(this); body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(14),dp(10),dp(14),dp(20)); scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root); refresh(); handler.post(networkWatch);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},1);
    }


    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) { super.onRequestPermissionsResult(request,permissions,results); if (request == 1) refresh(); }
    @Override protected void onStop() { super.onStop(); if (scanning || testing) { generation.incrementAndGet(); scanning = false; testing = false; status.setText("Diagnostics stopped in background"); } }
    @Override protected void onResume() { super.onResume(); if (body != null) render(); }
    @Override protected void onDestroy() { generation.incrementAndGet(); handler.removeCallbacks(networkWatch); worker.shutdownNow(); super.onDestroy(); }


    private void refresh() {
        generation.incrementAndGet(); scanning = false; testing = false; scanned = false; devices = new ArrayList<>(); internet = "Not tested.";
        try { snapshot = new WifiSnapshot(this); status.setText("Connected Wi-Fi • diagnostics ready"); }
        catch (Exception e) { snapshot = null; status.setText(e.getMessage() == null ? "Wi-Fi unavailable" : e.getMessage()); }
        render();
    }


    private void render() {
        body.removeAllViews();
        if (snapshot == null) { section("Wi-Fi unavailable", "Connect directly to your own Wi-Fi network. Mobile-only and VPN connections are excluded."); body.addView(button("Refresh connection", this::refresh)); return; }
        switch (currentPage) {
            case "Devices": showDevices(); break;
            case "Map": showMap(); break;
            case "Security": showSecurity(); break;
            case "Nearby Wi-Fi": showNearby(); break;
            case "Internet": showInternet(); break;
            default: section("Current connection",snapshot.details()); body.addView(button("Refresh connection", this::refresh)); scanButton(); break;
        }
    }


    private void scanButton() {
        if (scanning) body.addView(button("Cancel scan", () -> { generation.incrementAndGet(); scanning = false; status.setText("Scan cancelled"); render(); }));
        else body.addView(button("Scan my Wi-Fi", () -> new AlertDialog.Builder(this).setTitle("Scan this private network?").setMessage("Use only on a network you own or have permission to inspect. Checks up to 255 local IPv4 addresses and seven common TCP services, without sending application commands.").setNegativeButton("Cancel",null).setPositiveButton("Scan", (d,w) -> startScan()).show()));
    }


    private void startScan() {
        if (scanning || testing || snapshot == null) return;
        WifiSnapshot captured = snapshot;
        if (NetworkScope.targets(captured.own, captured.prefix).isEmpty()) { status.setText("No supported private IPv4 scan range"); return; }
        final int ticket = generation.incrementAndGet(); scanning = true; scanned = false; devices.clear(); status.setText("Scanning authorized local Wi-Fi…"); render();
        worker.submit(() -> {
            try {
                List<DeviceScanner.Device> found = DeviceScanner.scan(captured, () -> ticket != generation.get(), p -> { if (p % 5 == 0 || p == 100) runOnUiThread(() -> { if (ticket == generation.get()) status.setText("Scanning… " + p + "%"); }); });
                runOnUiThread(() -> { if (ticket == generation.get() && captured.current()) { devices = found; scanned = true; scanning = false; status.setText(found.size() + " responding endpoints found"); render(); } });
            } catch (Exception e) { runOnUiThread(() -> { if (ticket == generation.get()) { scanning = false; status.setText("Scan stopped or unavailable"); render(); } }); }
        });
    }


    private void showDevices() {
        section("Device discovery", "Only responding endpoints are shown. An unanswered probe does not mean a device is offline. Scan limited to the local /24 portion or smaller subnet. No MAC address or name is guessed.");
        section("This phone", snapshot.own < 0 ? "IPv4 unavailable" : NetworkScope.format(snapshot.own));
        section("Configured gateway", snapshot.gateway + "\nConfiguration, not a reachability result.");
        if (!scanned) section("Results", scanning ? "Scan in progress" : "No completed scan yet.");
        else if (devices.isEmpty()) section("Results", "No other endpoint responded to the tested TCP ports.");
        else for (DeviceScanner.Device d : devices) section(d.ip, d.description());
        scanButton();
    }


    private void showMap() {
        section("Logical network map", "Gateway and phone come from Android configuration. Other nodes are responding endpoints. Lines represent shared local network membership, not physical links or tracked locations.");
        if (snapshot.own >= 0) {
            NetworkMap map = new NetworkMap(); body.addView(map,new LinearLayout.LayoutParams(-1,dp(Math.max(240, 110 + ((devices.size()+3)/2)*65))));
        }
        scanButton();
    }


    private void showSecurity() {
        String security = snapshot.security.toUpperCase(Locale.ROOT);
        String risk = security.contains("WEP") || security.equals("OPEN") || security.equals("[ESS]") ? "Weak or unencrypted Wi-Fi indicated. Review router encryption." : security.contains("WPA") || security.contains("EAP") || security.contains("SAE") ? "Wi-Fi authentication/encryption reported; this does not establish overall security." : "Encryption status cannot be fully assessed.";
        section("Wi-Fi security", snapshot.security + "\n" + risk);
        section("Internet exposure", "Not assessed from outside your network. Local port results cannot prove public exposure, router firewall rules, or UPnP status.");
        section("Local services", scanned ? "Open ports are observations, not proof of vulnerabilities. Review any unexpected service." : "Run a device scan to inspect common TCP services.");
        if (scanned) for (DeviceScanner.Device d : devices) if (!d.open.isEmpty()) section(d.ip, "Confirmed reachable TCP: " + d.open);
        section("Privacy and trust", "No listener, root, packet interception, credential collection or automatic internet scans. Scan results are kept in memory. Devices are unverified; an IP address is not proof of identity.");
        scanButton();
    }


    private void showNearby() {
        section("Visible Wi-Fi networks", "Android-provided cached access point observations. May be stale; location permission and location services may be required.");
        body.addView(button("Request updated Wi-Fi scan", () -> { try { boolean accepted = snapshot.wifi.startScan(); status.setText(accepted ? "Wi-Fi refresh requested; reopen tab for results" : "Scan throttled or unavailable"); } catch (Exception e) { status.setText("Wi-Fi scan permission unavailable"); } }));
        try {
            List<ScanResult> results = new ArrayList<>(snapshot.wifi.getScanResults()); results.sort((a,b) -> Integer.compare(b.level,a.level));
            for (ScanResult r : results) section(r.SSID == null || r.SSID.isEmpty() ? "Hidden network" : r.SSID, "BSSID: " + r.BSSID + "\nSignal: " + r.level + " dBm\nFrequency: " + r.frequency + " MHz\n" + r.capabilities + "\nObservation age: " + Math.max(0, (SystemClock.elapsedRealtime()*1000L-r.timestamp)/1000000L) + " seconds");
            if (results.isEmpty()) section("No results", "Enable precise location for this app and Android location services, then request a scan.");
        } catch (Exception e) { section("Unavailable", "Android did not grant access to Wi-Fi scan results."); }
    }


    private void showInternet() {
        section("Internet diagnostics",internet);
        body.addView(button(testing ? "Test running…" : "Run optional internet test", () -> {
            if (scanning || testing) return;
            new AlertDialog.Builder(this).setTitle("External diagnostics").setMessage("Contacts ipinfo.io and speed.cloudflare.com via HTTPS. Those providers will see your public IP. Downloads up to 1 MB for a short speed estimate. No device list is sent.").setNegativeButton("Cancel",null).setPositiveButton("Test", (d,w) -> startInternet()).show();
        }));
        section("Measurement limits", "HTTPS latency includes connection setup. Short download estimate is not a full speed test. Upload speed and packet loss are not measured in this version.");
    }


    private void startInternet() {
        WifiSnapshot captured = snapshot; final int ticket = generation.incrementAndGet(); testing = true; internet = "Testing…"; render();
        worker.submit(() -> { String answer; try { answer = InternetDiagnostics.inspect(captured); } catch (Exception e) { answer = "Internet diagnostics unavailable."; } final String result = answer;
            runOnUiThread(() -> { if (ticket == generation.get() && captured.current()) { testing = false; internet = result; render(); } }); });
    }


    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String s, int size, int color) { TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); v.setTextIsSelectable(true); return v; }
    private GradientDrawable background(int color) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(14)); return d; }
    private Button button(String text, Runnable action) { Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setTextColor(MINT); b.setOnClickListener(v -> action.run()); return b; }
    private void section(String title, String content) {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16),dp(14),dp(16),dp(14)); box.setBackground(background(PANEL));
        TextView heading = label(title,17,INK); heading.setTypeface(null,Typeface.BOLD); box.addView(heading); TextView detail = label(content,14,MUTED); detail.setPadding(0,dp(8),0,0); detail.setLineSpacing(dp(3),1); box.addView(detail);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.bottomMargin = dp(10); body.addView(box,p);
    }


    private final class NetworkMap extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        NetworkMap() { super(MainActivity.this); setBackground(background(PANEL)); setContentDescription("Logical network map. See Devices for text equivalent."); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c); if (snapshot == null) return; float center = getWidth()/2f; float hubY = dp(40); node(c,center,hubY,"Gateway",snapshot.gateway);
            ArrayList<String[]> nodes = new ArrayList<>(); nodes.add(new String[]{"This phone",NetworkScope.format(snapshot.own)});
            for (DeviceScanner.Device d : devices) if (!d.ip.equals(snapshot.gateway)) nodes.add(new String[]{"Endpoint",d.ip});
            for (int i=0;i<nodes.size();i++) { float x = i%2==0 ? getWidth()*.25f : getWidth()*.75f; float y=dp(105+(i/2)*65); paint.setColor(0xff496477); paint.setStrokeWidth(dp(1)); c.drawLine(center,hubY+dp(15),x,y-dp(15),paint); }
            for (int i=0;i<nodes.size();i++) node(c,i%2==0 ? getWidth()*.25f : getWidth()*.75f,dp(105+(i/2)*65),nodes.get(i)[0],nodes.get(i)[1]);
        }
        private void node(Canvas c,float x,float y,String name,String ip) { paint.setColor(BG); c.drawRoundRect(x-dp(69),y-dp(20),x+dp(69),y+dp(23),dp(8),dp(8),paint); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(12)); paint.setColor(MINT); c.drawText(name,x,y-dp(3),paint); paint.setColor(INK); paint.setTextSize(dp(11)); c.drawText(ip,x,y+dp(13),paint); }
    }
}
