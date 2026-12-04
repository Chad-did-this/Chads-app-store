package com.chad.codeviewer.screens;

import android.app.Activity;
import android.app.Dialog;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.chad.codeviewer.files.FolderReader;
import com.chad.codeviewer.files.FolderReader.Item;
import com.chad.codeviewer.reader.CodeRenderer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_FOLDER = 1, PICK_FILES = 2;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Set<Item> expanded = new HashSet<>();
    private final Set<Item> loadingFolders = new HashSet<>();
    private final List<Item> opened = new ArrayList<>();
    private FolderReader files;
    private SharedPreferences preferences;
    private Item root, current;
    private String source = "";
    private boolean dark, blocks;
    private LinearLayout page, tree;
    private TextView title;
    private WebView reader;
    private Dialog browser;
    private AlertDialog loadingDialog;
    private int requestVersion;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        files = new FolderReader(getContentResolver());
        preferences = getSharedPreferences("viewer", MODE_PRIVATE);
        dark = preferences.getBoolean("dark", false);
        blocks = preferences.getBoolean("blocks", true);
        showHome();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private int ink() { return dark ? Color.rgb(232,234,240) : Color.rgb(32,35,42); }
    private int paper() { return dark ? Color.rgb(21,23,27) : Color.WHITE; }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(paper());
        return v;
    }

    private TextView label(String text, int size) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(ink());
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private Button button(String text, boolean red) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(red ? Color.WHITE : ink());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(red ? Color.rgb(190,40,48) : dark ? Color.rgb(42,45,53) : Color.rgb(239,241,245));
        bg.setCornerRadius(dp(10)); b.setBackground(bg);
        b.setPadding(dp(12), 0, dp(12), 0);
        return b;
    }

    private void showHome() {
        page = column(); page.setGravity(Gravity.CENTER); page.setPadding(dp(24),dp(24),dp(24),dp(24));
        setContentView(page);
        Button select = button("Select folder", true);
        page.addView(select, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        select.setOnClickListener(v -> pickFolder());
        Button open = button("Open files / ZIP", false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48)); p.topMargin=dp(10);
        page.addView(open,p); open.setOnClickListener(v -> pickFiles());
        String remembered = preferences.getString("folder", null);
        if (remembered != null) {
            Button recent = button("Last folder", false);
            LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(-1, dp(48)); q.topMargin=dp(10);
            page.addView(recent,q); recent.setOnClickListener(v -> loadFolder(Uri.parse(remembered)));
        }
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, PICK_FOLDER); } catch (RuntimeException e) { error("Folder picker unavailable."); }
    }

    private void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, PICK_FILES); } catch (RuntimeException e) { error("File picker unavailable."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK || data == null) return;
        if (request == PICK_FOLDER && data.getData() != null) {
            Uri uri = data.getData();
            try {
                if ((data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    preferences.edit().putString("folder",uri.toString()).apply();
                }
            } catch (SecurityException ignored) {}
            loadFolder(uri);
        } else if (request == PICK_FILES) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                for (int i=0;i<data.getClipData().getItemCount();i++) uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) uris.add(data.getData());
            if (!uris.isEmpty()) loadFiles(uris);
        }
    }

    private void loadFolder(Uri uri) {
        if (loadingDialog != null) return;
        showLoading("Loading folder and waiting for the complete file list…");
        int version = ++requestVersion;
        worker.execute(() -> {
            try {
                Item folder = files.root(uri); files.children(folder);
                runOnUiThread(() -> {
                    if (version == requestVersion && !isFinishing()) {
                        hideLoading();
                        setRoot(folder);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (version == requestVersion && !isFinishing()) {
                        hideLoading();
                        error("Cannot open folder: " + e.getMessage());
                    }
                });
            }
        });
    }

    private void loadFiles(List<Uri> uris) {
        int version = ++requestVersion;
        worker.execute(() -> {
            try {
                Item folder = new Item("Selected files", true, null); folder.loaded = true;
                for (Uri uri : uris) {
                    Item file = files.file(uri);
                    if (file.name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) folder.children.add(files.archive(uri));
                    else folder.children.add(file);
                }
                runOnUiThread(() -> { if (version == requestVersion && !isFinishing()) setRoot(folder); });
            } catch (Exception e) { runOnUiThread(() -> { if (version == requestVersion) error("Cannot open selection: " + e.getMessage()); }); }
        });
    }

    private void setRoot(Item folder) {
        if (browser != null) browser.dismiss();
        root = folder; current = null; source = ""; opened.clear(); expanded.clear(); loadingFolders.clear(); expanded.add(root);
        showReader(); showBrowser();
    }

    private void showReader() {
        if (reader != null) {
            if (reader.getParent() instanceof ViewGroup) ((ViewGroup)reader.getParent()).removeView(reader);
            reader.destroy();
        }
        page = column(); setContentView(page);
        getWindow().setStatusBarColor(paper());
        getWindow().setNavigationBarColor(paper());
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12),dp(6),dp(8),dp(6));
        title = label(current == null ? root.name : current.name,16);
        title.setTypeface(null, Typeface.BOLD); title.setMaxLines(2);
        bar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        Button switcher = button("Files",true); bar.addView(switcher,new LinearLayout.LayoutParams(dp(76),dp(44)));
        switcher.setOnClickListener(v -> showBrowser());
        page.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        reader = new WebView(this);
        reader.setBackgroundColor(paper());
        reader.getSettings().setJavaScriptEnabled(false);
        reader.getSettings().setAllowFileAccess(false);
        reader.getSettings().setAllowContentAccess(false);
        reader.getSettings().setBlockNetworkLoads(true);
        reader.getSettings().setBuiltInZoomControls(true);
        reader.getSettings().setDisplayZoomControls(false);
        page.addView(reader,new LinearLayout.LayoutParams(-1,0,1));
        if (current != null) render();
    }

    private void render() {
        final Item item = current;
        final String text = source;
        final boolean darkMode = dark, highlight = blocks;
        final int version = ++requestVersion;
        worker.execute(() -> {
            String html = CodeRenderer.render(text,darkMode,highlight,FolderReader.cpp(item.name));
            runOnUiThread(() -> {
                if (version == requestVersion && item == current && !isFinishing()) reader.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
            });
        });
    }

    private void showBrowser() {
        if (root == null) { showHome(); return; }
        if (browser != null && browser.isShowing()) return;
        browser = new Dialog(this);
        LinearLayout layout = column(); layout.setPadding(dp(12),dp(12),dp(12),dp(12));
        LinearLayout controls = new LinearLayout(this);
        Button choose = button("Select folder",false), open = button("Open files / ZIP",false), settings = button("Settings",false);
        controls.addView(choose,new LinearLayout.LayoutParams(0,dp(44),1));
        controls.addView(open,new LinearLayout.LayoutParams(0,dp(44),1));
        controls.addView(settings,new LinearLayout.LayoutParams(0,dp(44),1));
        choose.setOnClickListener(v -> pickFolder()); open.setOnClickListener(v -> pickFiles()); settings.setOnClickListener(v -> showSettings());
        layout.addView(controls);
        ScrollView scroll = new ScrollView(this); tree=column(); scroll.addView(tree);
        layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        browser.setContentView(layout);
        browser.show();
        if (browser.getWindow()!=null) browser.getWindow().setLayout(-1, -1);
        redrawTree();
    }

    private void redrawTree() {
        if (browser == null || !browser.isShowing()) return;
        tree.removeAllViews();
        if (!opened.isEmpty()) {
            TextView header=label("Open files",14); header.setTypeface(null,Typeface.BOLD);
            tree.addView(header,new LinearLayout.LayoutParams(-1,dp(35)));
            for (Item file : opened) addFileRow(file,1);
        }
        addNode(root,0);
    }

    private void addNode(Item item,int depth) {
        if (!item.folder) { addFileRow(item,depth); return; }
        TextView row=label(loadingFolders.contains(item) ? "Loading " + item.name + "…" :
            (expanded.contains(item) ? "▾  " : "▸  ") + item.name,15);
        row.setTypeface(null,Typeface.BOLD); row.setPadding(dp(Math.min(12,depth)*16+4),dp(8),dp(4),dp(8));
        tree.addView(row,new LinearLayout.LayoutParams(-1,-2));
        row.setOnClickListener(v -> {
            if (loadingFolders.contains(item)) return;
            if (expanded.remove(item)) { redrawTree(); return; }
            expanded.add(item);
            if (item.loaded) { redrawTree(); return; }
            Item selectedRoot = root;
            loadingFolders.add(item);
            redrawTree();
            worker.execute(() -> {
                try {
                    files.children(item);
                    runOnUiThread(() -> {
                        if (root != selectedRoot || isFinishing()) return;
                        loadingFolders.remove(item);
                        redrawTree();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (root != selectedRoot || isFinishing()) return;
                        loadingFolders.remove(item);
                        expanded.remove(item);
                        redrawTree();
                        error("Unable to read folder: " + e.getMessage());
                    });
                }
            });
        });
        if (expanded.contains(item) && item.loaded) for (Item child : item.children) addNode(child,depth+1);
    }

    private void addFileRow(Item item,int depth) {
        TextView row=label((item == current ? "●  " : "     ") + item.name,15);
        row.setPadding(dp(Math.min(12,depth)*16+4),dp(9),dp(4),dp(9));
        tree.addView(row,new LinearLayout.LayoutParams(-1,-2));
        row.setOnClickListener(v -> openFile(item));
    }

    private void openFile(Item item) {
        if (!FolderReader.readable(item.name)) { error("This file is not a supported text or code file."); return; }
        int version=++requestVersion;
        worker.execute(() -> {
            try {
                String code = files.read(item);
                runOnUiThread(() -> {
                    if (version != requestVersion || isFinishing()) return;
                    current=item; source=code;
                    if (!opened.contains(item)) opened.add(item);
                    title.setText(item.name);
                    if (browser != null) browser.dismiss();
                    render();
                });
            } catch (Exception e) { runOnUiThread(() -> { if (version == requestVersion) error("Cannot read file: " + e.getMessage()); }); }
        });
    }

    private void showSettings() {
        LinearLayout settings=column(); settings.setPadding(dp(20),dp(12),dp(20),dp(12));
        CheckBox theme=new CheckBox(this); theme.setText("Dark mode"); theme.setTextColor(ink()); theme.setChecked(dark);
        CheckBox highlight=new CheckBox(this); highlight.setText("Function and control-block backgrounds"); highlight.setTextColor(ink()); highlight.setChecked(blocks);
        settings.addView(theme); settings.addView(highlight);
        new AlertDialog.Builder(this).setTitle("Settings").setView(settings)
            .setPositiveButton("Done",(d,w) -> {
                dark=theme.isChecked(); blocks=highlight.isChecked();
                preferences.edit().putBoolean("dark",dark).putBoolean("blocks",blocks).apply();
                if (browser != null) browser.dismiss();
                showReader(); showBrowser();
            }).setNegativeButton("Cancel",null).show();
    }

    private void showLoading(String message) {
        loadingDialog = new AlertDialog.Builder(this)
            .setTitle("Loading files")
            .setMessage(message)
            .setCancelable(false)
            .create();
        loadingDialog.show();
    }

    private void hideLoading() {
        if (loadingDialog == null) return;
        loadingDialog.dismiss();
        loadingDialog = null;
    }

    private void error(String message) {
        if (!isFinishing()) new AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK",null).show();
    }

    @Override public void onBackPressed() {
        if (root != null) showBrowser(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        requestVersion++; worker.shutdownNow();
        hideLoading();
        if (browser != null) browser.dismiss();
        if (reader != null) { if (reader.getParent() instanceof ViewGroup) ((ViewGroup)reader.getParent()).removeView(reader); reader.destroy(); }
        super.onDestroy();
    }
}
