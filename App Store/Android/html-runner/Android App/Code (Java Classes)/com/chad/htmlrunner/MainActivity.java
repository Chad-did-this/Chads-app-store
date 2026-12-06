package com.chad.htmlrunner;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.chad.htmlrunner.browser.DevicePermissions;
import com.chad.htmlrunner.browser.LocalHttpsOrigin;
import com.chad.htmlrunner.browser.WebsiteChromeClient;
import com.chad.htmlrunner.browser.WebsiteDownloads;
import com.chad.htmlrunner.browser.WebsiteProblems;
import com.chad.htmlrunner.storage.WebsiteImporter;
import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int OPEN_FILE = 31;
    private static final int OPEN_FOLDER = 32;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout layout;
    private WebView web;
    private LocalHttpsOrigin origin;
    private DevicePermissions permissions;
    private WebsiteChromeClient chrome;
    private WebsiteDownloads downloads;
    private File project;
    private CancellationSignal importCancellation;
    private WebsiteProblems problems;
    private TextView problemSummary;
    private boolean importing;
    private boolean destroyed;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        showHome();
        openIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openIntent(intent);
    }

    private void openIntent(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null)
            importProject(intent.getData(), false);
    }





    private void showHome() {
        closeWebsite();
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20), dp(24), dp(20), dp(20));
        TextView title = new TextView(this);
        title.setText("HTML Runner");
        title.setTextSize(30);
        layout.addView(title);
        TextView description = new TextView(this);
        description.setText("Run your HTML locally. Select a single HTML file or an entire website folder.\n\nOnly open files you trust. Local websites can request device permissions and connect to the internet.");
        description.setTextSize(16);
        description.setPadding(0, dp(12), 0, dp(20));
        layout.addView(description);
        layout.addView(button("Open HTML file", v -> pick(false)));
        layout.addView(button("Open website folder", v -> pick(true)));
        setContentView(layout);
    }

    private Button button(String label, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(click);
        return button;
    }

    private int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density + .5f);
    }





    private void pick(boolean folder) {
        if (importing) return;
        Intent intent = folder ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(intent, folder ? OPEN_FOLDER : OPEN_FILE); }
        catch (Exception e) { message("No compatible file provider"); }
    }

    private void importProject(Uri uri, boolean folder) {
        if (importing || destroyed) return;
        importing = true;
        closeWebsite();
        layout.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("Importing website…");
        loading.setTextSize(20);
        layout.addView(loading);
        File destination = new File(getCacheDir(), "html-runner-" + UUID.randomUUID());
        CancellationSignal cancellation = new CancellationSignal();
        importCancellation = cancellation;
        worker.execute(() -> {
            try {
                List<String> entries = new WebsiteImporter(getContentResolver(), cancellation).copy(uri, folder, destination);
                runOnUiThread(() -> {
                    importing = false;
                    if (importCancellation == cancellation) importCancellation = null;
                    if (destroyed || cancellation.isCanceled()) {
                        WebsiteImporter.remove(destination);
                        if (!destroyed) showHome();
                        return;
                    }
                    project = destination;
                    if (entries.size() == 1) runWebsite(entries.get(0));
                    else new AlertDialog.Builder(this).setTitle("Choose the starting HTML file")
                        .setItems(entries.toArray(new String[0]), (dialog, which) -> runWebsite(entries.get(which)))
                        .setOnCancelListener(dialog -> showHome()).show();
                });
            } catch (Exception e) {
                WebsiteImporter.remove(destination);
                runOnUiThread(() -> {
                    importing = false;
                    if (importCancellation == cancellation) importCancellation = null;
                    if (!destroyed) {
                        showHome();
                        if (!cancellation.isCanceled()) new AlertDialog.Builder(this)
                            .setTitle("Website import failed")
                            .setMessage(e.getMessage())
                            .setPositiveButton("OK", null).show();
                    }
                });
            }
        });
    }





    private void runWebsite(String entry) {
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.addView(button("Home", v -> showHome()));
        toolbar.addView(button("Back", v -> { if (web.canGoBack()) web.goBack(); }));
        toolbar.addView(button("Reload", v -> web.reload()));
        layout.addView(toolbar);
        problemSummary = new TextView(this);
        problemSummary.setTextColor(0xff9c2525);
        problemSummary.setBackgroundColor(0xffffefee);
        problemSummary.setPadding(dp(10), dp(8), dp(10), dp(8));
        problemSummary.setMaxLines(3);
        problemSummary.setVisibility(View.GONE);
        problemSummary.setOnClickListener(view -> showProblems());
        layout.addView(problemSummary);
        problems = new WebsiteProblems(() -> runOnUiThread(this::refreshProblems));
        web = new WebView(this);
        web.setKeepScreenOn(true);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setGeolocationEnabled(true);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        origin = new LocalHttpsOrigin(project, problems, worker);
        web.setWebViewClient(origin);
        permissions = new DevicePermissions(this, web, origin);
        chrome = new WebsiteChromeClient(this, permissions, origin, problems);
        web.setWebChromeClient(chrome);
        downloads = new WebsiteDownloads(this, web, origin);
        web.setDownloadListener(downloads::download);
        layout.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        web.loadUrl(origin.url(entry));
    }





    @Override
    public void onRequestPermissionsResult(int requestCode, String[] requested, int[] grants) {
        super.onRequestPermissionsResult(requestCode, requested, grants);
        if (requestCode == DevicePermissions.REQUEST && permissions != null) permissions.finish();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request == OPEN_FILE || request == OPEN_FOLDER) && result == RESULT_OK && data != null && data.getData() != null) {
            importProject(data.getData(), request == OPEN_FOLDER);
        } else if (request == WebsiteChromeClient.PICK && chrome != null) chrome.result(result, data);
        else if (request == WebsiteDownloads.SAVE && downloads != null) downloads.result(result, data);
    }

    @Override
    public void onBackPressed() {
        if (importing) {
            if (importCancellation != null) importCancellation.cancel();
            return;
        }
        if (web != null && web.canGoBack()) web.goBack();
        else if (web != null) showHome();
        else super.onBackPressed();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }





    private void refreshProblems() {
        if (problems == null || problemSummary == null || problems.count() == 0) return;
        problemSummary.setText("Website problems (" + problems.count() + ") — tap for details\n" + problems.first());
        problemSummary.setVisibility(View.VISIBLE);
    }

    private void showProblems() {
        if (problems == null || problems.count() == 0) return;
        String details = problems.details();
        new AlertDialog.Builder(this).setTitle("Website problems").setMessage(details)
            .setPositiveButton("Copy details", (dialog, which) -> {
                ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("HTML Runner website problems", details));
            }).setNegativeButton("Close", null).show();
    }

    private void closeWebsite() {
        if (problems != null) problems.close();
        if (chrome != null) chrome.close();
        if (permissions != null) permissions.cancel();
        if (downloads != null) downloads.close();
        if (web != null) {
            web.stopLoading();
            if (web.getParent() instanceof LinearLayout) ((LinearLayout)web.getParent()).removeView(web);
            web.destroy();
        }
        web = null;
        problems = null;
        problemSummary = null;
        origin = null;
        permissions = null;
        chrome = null;
        downloads = null;
        if (project != null) { WebsiteImporter.remove(project); project = null; }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (importCancellation != null) importCancellation.cancel();
        worker.shutdownNow();
        closeWebsite();
        super.onDestroy();
    }

    private void message(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
