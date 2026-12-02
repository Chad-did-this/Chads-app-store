package com.chad.rammanager.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import com.chad.rammanager.control.*;
import com.chad.rammanager.memory.MemoryMonitor;
import rikka.shizuku.Shizuku;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MemoryMonitor monitor;
    private RetentionPolicy policy;
    private TextView memory, pressure, connection, result;
    private ProgressBar bar;
    private Button apply, restore, inspect;
    private Spinner preset;
    private LinearLayout content;
    private volatile IRamControl service;
    private boolean binding, busy, closed;
    private Shizuku.UserServiceArgs args;
    private final int[] limits = {64, 128, 256};
    private final Shizuku.OnRequestPermissionResultListener permission = (requestCode, grantResult) -> {
        if (requestCode == 7) handler.post(() -> { if (grantResult == PackageManager.PERMISSION_GRANTED) connect(); else connection.setText("Permission denied"); });
    };
    private final Shizuku.OnBinderDeadListener dead = () -> handler.post(() -> { service = null; binding = false; updateConnection("Shizuku disconnected"); });
    private final ServiceConnection link = new ServiceConnection() {
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (closed) return;
            service = IRamControl.Stub.asInterface(binder);
            updateConnection("Connected — system controls available");
            execute(s -> "Stored cached-process override: " + s.readLimit() + " (null = system default). Verify effective policy using diagnostics.");
        }
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            binding = false;
            updateConnection("Service disconnected");
        }
    };
    private final Runnable tick = new Runnable() {
        public void run() { refreshMemory(); handler.postDelayed(this, 1500); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        monitor = new MemoryMonitor(this);
        policy = new RetentionPolicy(getSharedPreferences("retention", MODE_PRIVATE));
        args = new Shizuku.UserServiceArgs(new ComponentName(this, RamControlService.class)).daemon(false).processNameSuffix("ram_control").version(1);
        buildUi();
        Shizuku.addRequestPermissionResultListener(permission);
        Shizuku.addBinderDeadListener(dead);
        updateConnection("Not connected — monitor still works");
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(8), 0, dp(8));
        content.addView(view);
        return view;
    }

    private Button button(String label, Runnable action) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setOnClickListener(v -> action.run());
        content.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(30));
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        setContentView(scroll);
        text("RAM Manager", 32, Color.WHITE);
        text("Keep apps ready. Do not clear memory unnecessarily.", 16, 0xffa9bcc6);
        memory = text("Reading memory…", 27, 0xff69e0b0);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        content.addView(bar, new LinearLayout.LayoutParams(-1, dp(12)));
        pressure = text("", 15, 0xffa9bcc6);
        text("App retention", 23, Color.WHITE);
        connection = text("", 15, 0xffa9bcc6);
        button("Connect Shizuku", this::connect);
        preset = new Spinner(this);
        preset.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"64 cached processes", "128 cached processes (recommended trial)", "256 cached processes (experimental)"}));
        preset.setSelection(1);
        content.addView(preset);
        apply = button("Apply selected limit", () -> new AlertDialog.Builder(this).setTitle("Change cached-process limit?").setMessage("Android can still terminate apps under memory pressure. Higher limits may use more memory. Your original setting will be backed up.").setNegativeButton("Cancel", null).setPositiveButton("Apply", (d,w) -> { int selected = limits[preset.getSelectedItemPosition()]; execute(s -> policy.apply(s, selected)); }).show());
        restore = button("Restore original setting", () -> execute(policy::restore));
        inspect = button("Read system settings and recent app exits", () -> execute(s -> { String report = s.diagnostics(); handler.post(() -> showReport(report)); return "Diagnostic report read. Reason reporting depends on firmware."; }));
        result = text("No system changes made.", 15, 0xff69e0b0);
        text("Background restrictions", 23, Color.WHITE);
        button("Open battery settings", () -> open(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)));
        button("Choose an app to review its settings", this::chooseApp);
        button("Open developer options", () -> open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        text("Check DuraSpeed if present and Background process limit (Standard limit). No RAM cleaning, no automatic killing, no low-memory safety bypass.", 14, 0xffa9bcc6);
    }

    private void refreshMemory() {
        ActivityManager.MemoryInfo info = monitor.read();
        int used = info.totalMem > 0 ? (int)Math.max(0, Math.min(100, Math.round(100.0 * (info.totalMem - info.availMem) / info.totalMem))) : 0;
        memory.setText(MemoryMonitor.gib(info.availMem) + " available");
        bar.setProgress(used);
        pressure.setText(used + "% not available • " + MemoryMonitor.gib(info.totalMem) + " total usable RAM\nAndroid low memory: " + (info.lowMemory ? "YES" : "No") + " • reported threshold " + MemoryMonitor.gib(info.threshold));
    }

    private void connect() {
        if (closed || binding || service != null) return;
        try {
            if (!Shizuku.pingBinder()) { updateConnection("Start Shizuku using wireless debugging, then reconnect."); return; }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) { Shizuku.requestPermission(7); return; }
            binding = true;
            updateConnection("Connecting…");
            Shizuku.bindUserService(args, link);
        } catch (Exception error) { binding = false; updateConnection("Connection failed: " + error.getMessage()); }
    }

    private void updateConnection(String value) {
        if (closed) return;
        connection.setText(value);
        setButtons();
    }

    private void setButtons() {
        boolean enabled = service != null && !busy;
        apply.setEnabled(enabled);
        restore.setEnabled(enabled);
        inspect.setEnabled(enabled);
        preset.setEnabled(!busy);
    }

    private interface Action { String run(IRamControl service) throws Exception; }

    private void execute(Action action) {
        IRamControl current = service;
        if (closed || current == null || busy) return;
        busy = true;
        setButtons();
        result.setText("Reading or applying…");
        worker.execute(() -> {
            String message;
            try { message = action.run(current); } catch (Exception error) { message = "Error: " + error.getMessage(); }
            final String output = message;
            handler.post(() -> { if (closed) return; busy = false; result.setText(output); setButtons(); });
        });
    }

    private void showReport(String report) {
        if (closed) return;
        TextView body = new TextView(this);
        body.setText(report);
        body.setTextIsSelectable(true);
        body.setPadding(dp(16), dp(10), dp(16), dp(10));
        ScrollView area = new ScrollView(this);
        area.addView(body);
        new AlertDialog.Builder(this).setTitle("System diagnostics").setView(area).setPositiveButton("Close", null).setNeutralButton("Copy", (d,w) -> getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("RAM diagnostics", report))).show();
    }

    private void chooseApp() {
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        TreeMap<String,String> labels = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo app : apps) labels.put(app.loadLabel(getPackageManager()) + " — " + app.activityInfo.packageName, app.activityInfo.packageName);
        String[] names = labels.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("App settings").setItems(names, (d,w) -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + labels.get(names[w]))))).show();
    }

    private void open(Intent intent) {
        try { startActivity(intent); } catch (ActivityNotFoundException error) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(tick); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override protected void onDestroy() {
        closed = true;
        handler.removeCallbacks(tick);
        Shizuku.removeRequestPermissionResultListener(permission);
        Shizuku.removeBinderDeadListener(dead);
        if (binding) try { Shizuku.unbindUserService(args, link, true); } catch (Exception ignored) {}
        worker.shutdown();
        super.onDestroy();
    }
}