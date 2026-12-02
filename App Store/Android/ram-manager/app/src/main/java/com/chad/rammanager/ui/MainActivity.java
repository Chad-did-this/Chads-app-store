package com.chad.rammanager.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.*;
import com.chad.rammanager.apps.AppSettings;
import com.chad.rammanager.memory.MemoryMonitor;
import com.chad.rammanager.diagnostics.DeviceConditions;
import com.chad.rammanager.history.HistoryStore;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MemoryMonitor monitor;
    private DeviceConditions conditions;
    private HistoryStore history;
    private AppSettings appSettings;
    private TextView memory, pressure, device, logging, recent;
    private ProgressBar bar;
    private LinearLayout content;
    private boolean active, closed, saving;
    private String session;
    private long lastSample;
    private boolean lastLow;
    private static final int SAMPLE_MS = 30000;
    private static final int ACCENT = 0xff69e0b0;
    private static final int MUTED = 0xffa9bcc6;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;
            refresh();
            handler.postDelayed(this, 2000);
        }
    };


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        monitor = new MemoryMonitor(this);
        conditions = new DeviceConditions(this);
        history = new HistoryStore(this);
        appSettings = new AppSettings(this);
        buildUi();
    }


    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }


    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(8), 0, dp(8));
        content.addView(view);
        return view;
    }


    private void button(String label, Runnable action) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setOnClickListener(v -> action.run());
        content.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }


    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(30));
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        setContentView(scroll);
        text("RAM Manager \"Failed Idea\"", 32, Color.WHITE);
        text("V2 • No root, debugging, extra permissions or other apps.", 15, MUTED);
        memory = text("Reading RAM…", 27, ACCENT);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        content.addView(bar, new LinearLayout.LayoutParams(-1, dp(12)));
        pressure = text("", 16, Color.WHITE);

        text("Device conditions", 23, Color.WHITE);
        device = text("", 15, MUTED);

        text("Memory history", 23, Color.WHITE);
        logging = text("Records every 30 seconds while this screen is visible. No background recording.", 14, MUTED);
        recent = text("Loading saved history…", 15, Color.WHITE);
        button("Mark an unexpected app closure", () -> recordNow("User reported app closure"));
        button("View recorded history", this::showHistory);
        button("Copy history report", this::copyHistory);
        button("Clear recorded history", () -> new AlertDialog.Builder(this).setTitle("Clear local history?").setMessage("This only removes RAM Manager's recorded samples. It does not clear system RAM.").setNegativeButton("Cancel", null).setPositiveButton("Clear", (d,w) -> worker.execute(() -> {
            try { history.clear(); handler.post(() -> { if (!closed) recent.setText("History cleared."); }); }
            catch (Exception e) { handler.post(() -> showError(e)); }
        })).show());

        text("App retention settings", 23, Color.WHITE);
        button("Choose an app to review", this::chooseApp);
        button("Battery saver settings", () -> open(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)));
        button("Battery optimization settings", () -> open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        button("Developer options", () -> open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        text("Check your app's battery usage setting, DuraSpeed if present, and Background process limit (Standard limit). These are manual Android controls; RAM Manager cannot change them itself.", 15, MUTED);
        text("What we can know", 23, Color.WHITE);
        text("Android's low-memory flag and available RAM are system-reported estimates. A user-marked closure is not an operating-system exit record. RAM Manager cannot inspect other apps' exact memory, automatically detect their termination, or stop Android from killing them. Missing history means no sample was recorded.", 14, MUTED);
        if (getSharedPreferences("retention", MODE_PRIVATE).contains("original")) {
            text("Previous version warning: a saved original cached-process setting exists. V2 cannot restore that setting without privileged access. Updating does not reverse a previous system change.", 15, 0xffffcd77);
        }
    }


    private void refresh() {
        ActivityManager.MemoryInfo info = monitor.read();
        DeviceConditions.Snapshot snapshot = conditions.read();
        int used = MemoryMonitor.usedPercent(info.totalMem, info.availMem);
        memory.setText(MemoryMonitor.gib(info.availMem) + " available");
        bar.setProgress(used);
        pressure.setText(used + "% not available • " + MemoryMonitor.gib(info.totalMem) + " total usable RAM\nNot available: " + MemoryMonitor.gib(Math.max(0, info.totalMem - info.availMem)) + "\nLow memory: " + (info.lowMemory ? "YES" : "No") + "\nReported low-memory threshold: " + MemoryMonitor.gib(info.threshold));
        pressure.setTextColor(info.lowMemory ? 0xffffb580 : Color.WHITE);
        device.setText("Battery saver: " + (snapshot.saver ? "On" : "Off") + "\nBattery: " + (snapshot.battery < 0 ? "Unavailable" : snapshot.battery + "%") + "\nBattery temperature: " + snapshot.temperatureText() + "\nSystem thermal status: " + DeviceConditions.thermalName(snapshot.thermal) + "\nRAM Manager background restricted: " + (snapshot.ownRestricted ? "Yes" : "No"));
        long now = SystemClock.elapsedRealtime();
        if (!saving && (lastSample == 0 || now - lastSample >= SAMPLE_MS || lastLow != info.lowMemory)) {
            String event = lastSample == 0 ? "Screen session started" : (lastLow != info.lowMemory ? "Low-memory flag changed" : "Sample");
            save(info, snapshot, event);
        }
    }


    private void recordNow(String event) {
        save(monitor.read(), conditions.read(), event);
        Toast.makeText(this, "Recording current conditions, not the earlier moment of closure.", Toast.LENGTH_LONG).show();
    }


    private void save(ActivityManager.MemoryInfo info, DeviceConditions.Snapshot snapshot, String event) {
        lastSample = SystemClock.elapsedRealtime();
        lastLow = info.lowMemory;
        saving = true;
        String currentSession = session;
        worker.execute(() -> {
            try {
                history.add(currentSession, info, snapshot, event);
                List<HistoryStore.Row> rows = history.recent(120);
                handler.post(() -> {
                    if (closed) return;
                    saving = false;
                    int low = 0;
                    long min = Long.MAX_VALUE;
                    for (HistoryStore.Row row : rows) {
                        if (row.low) low++;
                        min = Math.min(min, row.available);
                    }
                    recent.setText("Last " + rows.size() + " saved samples\nLowest available: " + (rows.isEmpty() ? "—" : MemoryMonitor.gib(min)) + "\nLow-memory samples: " + low + "\nLast record: " + formatTime(rows.get(0).time));
                });
            } catch (Exception error) {
                handler.post(() -> { saving = false; showError(error); });
            }
        });
    }


    private String formatTime(long time) {
        return new SimpleDateFormat("MMM d HH:mm:ss", Locale.getDefault()).format(new Date(time));
    }


    private String report(List<HistoryStore.Row> rows) {
        StringBuilder out = new StringBuilder("RAM Manager V2 — local observations\nSamples are only recorded while visible. User reports are not verified exit reasons.\nNewest first. Gaps between sessions are unobserved.\n");
        HistoryStore.Row previous = null;
        for (HistoryStore.Row row : rows) {
            if (previous != null && (!previous.session.equals(row.session) || Math.abs(previous.time - row.time) > 45000)) out.append("\n--- observation gap ---\n");
            out.append(formatTime(row.time)).append(" | ").append(row.event).append("\nAvailable ").append(MemoryMonitor.gib(row.available)).append(" / ").append(MemoryMonitor.gib(row.total)).append(" | Low memory ").append(row.low ? "YES" : "No").append(" | Threshold ").append(MemoryMonitor.gib(row.threshold)).append("\nBattery saver ").append(row.saver ? "On" : "Off").append(" | Thermal ").append(DeviceConditions.thermalName(row.thermal)).append(" | Battery ").append(row.battery < 0 ? "Unknown" : row.battery + "%").append(" | Battery temp ").append(row.temperature == Integer.MIN_VALUE ? "Unknown" : String.format(Locale.US, "%.1f C", row.temperature / 10.0)).append("\n\n");
            previous = row;
        }
        return out.toString();
    }


    private void showHistory() {
        worker.execute(() -> {
            try {
                String value = report(history.recent(120));
                handler.post(() -> {
                    if (closed) return;
                    TextView body = new TextView(this);
                    body.setText(value);
                    body.setTextIsSelectable(true);
                    body.setPadding(dp(16), dp(10), dp(16), dp(10));
                    ScrollView area = new ScrollView(this);
                    area.addView(body);
                    new AlertDialog.Builder(this).setTitle("Recent history (up to 120 records)").setView(area).setPositiveButton("Close", null).show();
                });
            } catch (Exception error) { handler.post(() -> showError(error)); }
        });
    }


    private void copyHistory() {
        worker.execute(() -> {
            try {
                String value = report(history.recent(500));
                handler.post(() -> {
                    if (closed) return;
                    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("RAM history", value));
                    Toast.makeText(this, "Copied up to 500 records", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception error) { handler.post(() -> showError(error)); }
        });
    }


    private void chooseApp() {
        TreeMap<String,String> apps = appSettings.launchable();
        String[] names = apps.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Choose an installed app").setItems(names, (d,w) -> {
            String packageName = apps.get(names[w]);
            String exemption = conditions.batteryExempt(packageName) ? "Exempt from standard battery optimizations." : "Not exempt from standard battery optimizations.";
            new AlertDialog.Builder(this).setTitle(names[w]).setMessage(exemption + "\nThis does not reveal every vendor restriction. Open app settings to check background battery usage.").setNegativeButton("Cancel", null).setPositiveButton("Open app settings", (dialog,which) -> open(appSettings.details(packageName))).show();
        }).show();
    }


    private void open(Intent intent) {
        try { startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException error) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }


    private void showError(Exception error) {
        if (!closed) logging.setText("History error: " + error.getClass().getSimpleName());
    }


    @Override protected void onResume() {
        super.onResume();
        active = true;
        session = UUID.randomUUID().toString();
        lastSample = 0;
        handler.removeCallbacks(tick);
        handler.post(tick);
    }


    @Override protected void onPause() {
        active = false;
        handler.removeCallbacks(tick);
        super.onPause();
    }


    @Override protected void onDestroy() {
        closed = true;
        handler.removeCallbacks(tick);
        worker.execute(history::close);
        worker.shutdown();
        super.onDestroy();
    }
}
