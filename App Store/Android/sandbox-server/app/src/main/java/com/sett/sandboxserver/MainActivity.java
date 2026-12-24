package com.sett.sandboxserver;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class MainActivity extends Activity {
    private Store store;
    private TextView status, traffic, publicFiles, draftFiles, tunnelStatus, publicAddress;
    private Button copyLink;
    private EditText fileName, editor;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() { refreshStatus(); handler.postDelayed(this, 1000); }
    };
    private static final int PANEL = 0xff22303d, LIGHT = 0xffdce8ee, GREEN = 0xff7ee8cb;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        try { store = new Store(getFilesDir().toPath()); }
        catch (Exception e) { toast("Cannot initialize private storage"); finish(); return; }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff111820);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        scroll.addView(root);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
            scroll.requestApplyInsets();
        }

        TextView title = label(root, "Sandbox Server", 29);
        title.setTextColor(GREEN);
        label(root, "Private workspace  •  Public read-only access", 13);
        status = label(root, "Offline", 21);
        traffic = label(root, "", 13);
        row(root, "Start local", v -> startServer(false), "Stop all", v -> {
            stopService(new Intent(this, ServerService.class));
            refreshStatus();
        });
        label(root, "Local origin", 15);
        label(root, "http://127.0.0.1:8787", 17);
        label(root, "Public HTTPS address", 19);
        tunnelStatus = label(root, "Public access off", 14);
        publicAddress = label(root, "Not published", 17);
        publicAddress.setTextIsSelectable(true);
        row(root, "Start public", v -> startServer(true), "Stop public", v -> {
            ServerService.tunnel.stop();
            refreshStatus();
        });
        copyLink = button(root, "Copy public link", v -> {
            String link = ServerService.tunnel.verifiedUrl();
            if (link.isEmpty()) { toast("No verified public link yet"); return; }
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Sandbox Server", link));
            toast("Public link copied");
        });
        copyLink.setEnabled(false);
        label(root, "Only published files are public. Visitors never join your Wi-Fi or hotspot. Requests still use your internet data.", 13);

        label(root, "Allowed requests", 19);
        label(root, "GET /status\nGET /files (or /)\nGET /read?name=FILE\nGET /download?name=FILE\nAll other requests are denied.", 14);
        label(root, "Published files", 21);
        publicFiles = label(root, "", 15);
        label(root, "Private drafts", 21);
        draftFiles = label(root, "", 15);
        button(root, "Open draft", v -> chooseDraft());

        fileName = new EditText(this);
        fileName.setSingleLine(true);
        fileName.setHint("Filename, e.g. welcome.txt");
        root.addView(fileName, full());
        editor = new EditText(this);
        editor.setHint("Create or edit a private text file");
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editor.setGravity(android.view.Gravity.TOP);
        editor.setMinLines(5);
        root.addView(editor, full());
        row(root, "Save draft", v -> perform(() -> {
            store.saveDraft(name(), editor.getText().toString().getBytes(StandardCharsets.UTF_8));
            toast("Private draft saved");
        }), "Publish", v -> new AlertDialog.Builder(this)
                .setTitle("Publish this saved draft?")
                .setMessage("Anyone with the public URL can read or download this file. Unsaved changes are not published.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Publish", (d,w) -> perform(() -> {
                    store.publish(name()); toast("Published");
                })).show());
        row(root, "Unpublish", v -> perform(() -> {
            store.unpublish(name()); toast("Removed from public listing");
        }), "Delete draft", v -> new AlertDialog.Builder(this).setTitle("Delete private draft?")
                .setMessage("The published copy, if any, is unaffected.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d,w) -> perform(() -> {
                    store.deleteDraft(name()); editor.setText(""); toast("Draft deleted");
                })).show());

        TextView limits = label(root, "60 total requests/minute · 10 connections · 1 MiB/file\nNo shared-storage or hotspot permissions.", 13);
        limits.setTextColor(GREEN);
        refreshFiles();
    }

    private String name() { return fileName.getText().toString().trim(); }

    private void startServer(boolean publish) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        try { Intent intent = new Intent(this, ServerService.class);
            if (publish) intent.setAction(ServerService.START_PUBLIC);
            startForegroundService(intent); }
        catch (RuntimeException e) { toast("Android refused server startup"); }
    }

    private void chooseDraft() {
        perform(() -> {
            List<String> names = store.draftNames();
            if (names.isEmpty()) { toast("No private drafts yet"); return; }
            new AlertDialog.Builder(this).setTitle("Open draft").setItems(names.toArray(new String[0]), (d,i) ->
                    perform(() -> {
                        String selected = names.get(i);
                        fileName.setText(selected);
                        editor.setText(new String(store.draft(selected), StandardCharsets.UTF_8));
                    })).show();
        });
    }

    private void refreshFiles() {
        try {
            List<String> visible = store.publicNames(), privateList = store.draftNames();
            publicFiles.setText(visible.isEmpty() ? "No public files" : String.join("\n", visible));
            draftFiles.setText(privateList.isEmpty() ? "No drafts" : String.join("\n", privateList));
        } catch (Exception e) { toast("Could not read file list"); }
    }

    private void refreshStatus() {
        if (status == null) return;
        status.setText(ServerService.state);
        tunnelStatus.setText(ServerService.tunnel.status());
        String url = ServerService.tunnel.verifiedUrl();
        publicAddress.setText(url.isEmpty() ? "Not publicly verified" : url);
        copyLink.setEnabled(!url.isEmpty());
        LocalHttpServer s = ServerService.server;
        traffic.setText(s == null ? "Not accepting requests"
                : "Allowed: " + s.api.allowed() + "  ·  Rejected: " + s.api.denied());
    }

    @Override protected void onStart() { super.onStart(); handler.post(refresh); }
    @Override protected void onStop() { handler.removeCallbacks(refresh); super.onStop(); }

    interface Operation { void run() throws Exception; }
    private void perform(Operation action) {
        try { action.run(); refreshFiles(); }
        catch (Exception e) { toast("Action failed. Check filename and file limits."); }
    }

    private TextView label(LinearLayout parent, String content, int size) {
        TextView t = new TextView(this);
        t.setText(content); t.setTextSize(size); t.setTextColor(LIGHT);
        t.setPadding(0, dp(12), 0, dp(6));
        parent.addView(t, full());
        return t;
    }
    private Button button(LinearLayout parent, String title, View.OnClickListener action) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false); b.setOnClickListener(action);
        parent.addView(b, full());
        return b;
    }
    private void row(LinearLayout parent, String a, View.OnClickListener clickA,
                     String b, View.OnClickListener clickB) {
        LinearLayout line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(line, full());
        for (int i = 0; i < 2; i++) {
            Button item = new Button(this); item.setText(i == 0 ? a : b);
            item.setAllCaps(false); item.setOnClickListener(i == 0 ? clickA : clickB);
            line.addView(item, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
    }
    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
}
