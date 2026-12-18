package com.chaddidthis.checkout.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.chaddidthis.checkout.barcode.BarcodeCodec;
import com.chaddidthis.checkout.barcode.BarcodeDisplay;
import com.chaddidthis.checkout.barcode.ImageBarcodeReader;
import com.chaddidthis.checkout.storage.BarcodeStore;
import com.chaddidthis.checkout.storage.SavedBarcode;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

public final class MainActivity extends Activity {
    private static final int IMAGE_REQUEST = 1601;
    private static final int INK = Color.rgb(23, 34, 44);
    private static final int MUTED = Color.rgb(91, 105, 116);
    private static final int GREEN = Color.rgb(23, 113, 78);
    private static final int PAPER = Color.WHITE;
    private BarcodeStore store;
    private LinearLayout root;
    private SavedBarcode displayed;
    private boolean collectionOpen;
    private boolean awaitingExternal;
    private boolean resetOnResume;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new BarcodeStore(this);
        if (state != null) {
            awaitingExternal = state.getBoolean("awaiting_external");
            if (state.getBoolean("collection")) {
                showCollection();
                return;
            }
            String displayedId = state.getString("displayed_id");
            for (SavedBarcode saved : store.all()) {
                if (saved.id.equals(displayedId)) {
                    showCode(saved);
                    return;
                }
            }
        }
        showPrimary();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        resetOnResume = false;
        showPrimary();
    }

    @Override
    protected void onStop() {
        super.onStop();
        resetOnResume = !awaitingExternal;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (resetOnResume && !awaitingExternal) {
            resetOnResume = false;
            showPrimary();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("collection", collectionOpen);
        out.putBoolean("awaiting_external", awaitingExternal);
        if (displayed != null) out.putString("displayed_id", displayed.id);
    }

    private void showPrimary() {
        SavedBarcode code = store.primary();
        if (code == null) showSetup();
        else showCode(code);
    }

    private void showSetup() {
        openPage(false);
        collectionOpen = true;
        displayed = null;
        TextView title = heading("Checkout Barcode");
        root.addView(title);
        root.addView(message("Save your self-checkout barcode once. Every time you open the app, it will be ready to scan."));
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(center, new LinearLayout.LayoutParams(-1, 0, 1));
        center.addView(action("Scan a barcode", true, view -> scanCamera()));
        center.addView(action("Import barcode image", false, view -> pickImage()));
        root.addView(message("Barcodes stay on this phone."));
    }

    private void showCode(SavedBarcode code) {
        final BitMatrix matrix;
        try {
            matrix = BarcodeCodec.encode(code.value, code.format);
        } catch (Exception exception) {
            showCollection();
            toast("This barcode format cannot be displayed.");
            return;
        }
        openPage(true);
        collectionOpen = false;
        displayed = code;
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = action("‹ Saved", false, view -> showCollection());
        top.addView(back, new LinearLayout.LayoutParams(-2, dp(52)));
        root.addView(top);
        TextView title = heading(code.name);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView ready = message("Ready to scan");
        ready.setGravity(Gravity.CENTER);
        ready.setTextColor(GREEN);
        root.addView(ready);

        BarcodeDisplay display = new BarcodeDisplay(this, matrix, BarcodeCodec.isLinear(code.format));
        root.addView(display, new LinearLayout.LayoutParams(-1, 0, 1));

        if (BarcodeCodec.isLinear(code.format)) {
            TextView value = message(code.value);
            value.setGravity(Gravity.CENTER);
            value.setTextColor(INK);
            value.setMaxLines(2);
            root.addView(value);
        }
        TextView format = message(code.format.name().replace('_', ' '));
        format.setGravity(Gravity.CENTER);
        root.addView(format);
    }

    private void showCollection() {
        openPage(false);
        collectionOpen = true;
        displayed = null;
        SavedBarcode primary = store.primary();
        if (primary != null) {
            root.addView(action("‹ Checkout", false, view -> showPrimary()));
        }
        root.addView(heading("Saved barcodes"));
        root.addView(action("+ Scan barcode", true, view -> scanCamera()));
        root.addView(action("Import image", false, view -> pickImage()));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        for (SavedBarcode code : store.all()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(12), dp(12), dp(8));
            row.setBackground(background(0xfff4f6f7, 16));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.topMargin = dp(12);
            list.addView(row, rowParams);
            boolean isPrimary = primary != null && code.id.equals(primary.id);
            TextView name = text(code.name, 19, INK);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name);
            row.addView(message((isPrimary ? "Opens on launch  •  " : "") + code.format.name().replace('_', ' ')));
            LinearLayout controls = new LinearLayout(this);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            Button open = action("Open", true, view -> showCode(code));
            controls.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
            Button options = action("Options", false, view -> codeOptions(code));
            controls.addView(options, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(controls);
        }
        if (store.all().isEmpty()) list.addView(message("No barcodes saved."));
    }

    private void codeOptions(SavedBarcode code) {
        new AlertDialog.Builder(this)
            .setTitle(code.name)
            .setItems(new String[]{"Open on app launch", "Delete"}, (dialog, index) -> {
                if (index == 0) {
                    store.setPrimary(code);
                    showPrimary();
                } else {
                    new AlertDialog.Builder(this)
                        .setTitle("Delete " + code.name + "?")
                        .setMessage("This removes the saved barcode from your phone.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (answer, which) -> {
                            store.delete(code);
                            showCollection();
                        })
                        .show();
                }
            }).show();
    }

    private void scanCamera() {
        awaitingExternal = true;
        try {
            new IntentIntegrator(this).setPrompt("Scan your barcode")
                .setBeepEnabled(false)
                .setBarcodeImageEnabled(false)
                .setOrientationLocked(false)
                .initiateScan();
        } catch (RuntimeException exception) {
            awaitingExternal = false;
            toast("Camera scanner could not open.");
        }
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        awaitingExternal = true;
        try {
            startActivityForResult(intent, IMAGE_REQUEST);
        } catch (RuntimeException exception) {
            awaitingExternal = false;
            toast("Image picker could not open.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        awaitingExternal = false;
        resetOnResume = false;
        if (requestCode == IMAGE_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                importImage(data.getData());
            }
            return;
        }
        IntentResult scan = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (scan != null && scan.getContents() != null) {
            try {
                saveScan(scan.getContents(), BarcodeFormat.valueOf(scan.getFormatName()));
            } catch (IllegalArgumentException exception) {
                toast("Unsupported barcode format.");
            }
        }
    }

    private void importImage(Uri uri) {
        toast("Reading barcode…");
        new Thread(() -> {
            try {
                Result result = ImageBarcodeReader.read(getContentResolver(), uri);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) saveScan(result.getText(), result.getBarcodeFormat());
                });
            } catch (Exception exception) {
                runOnUiThread(() -> toast("No readable barcode found. Try a clear, cropped image."));
            }
        }, "barcode-image-reader").start();
    }

    private void saveScan(String value, BarcodeFormat format) {
        try {
            BarcodeCodec.encode(value, format);
        } catch (Exception exception) {
            toast("This barcode cannot be saved for display.");
            return;
        }
        boolean first = store.primary() == null;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), dp(8));
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Barcode name");
        name.setText(first ? "Self-checkout" : "Barcode");
        form.addView(name);
        CheckBox primary = new CheckBox(this);
        primary.setText("Open this barcode on app launch");
        primary.setChecked(first);
        primary.setEnabled(!first);
        form.addView(primary);
        new AlertDialog.Builder(this)
            .setTitle("Save barcode")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (dialog, which) -> {
                String label = name.getText().toString().trim();
                SavedBarcode saved = store.add(label.isEmpty() ? "Barcode" : label, value, format, primary.isChecked());
                showCode(saved);
            })
            .show();
    }

    private void openPage(boolean scanning) {
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.screenBrightness = scanning ? 1.0f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(attributes);
        if (scanning) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAPER);
        int padding = dp(22);
        root.setPadding(padding, padding, padding, padding);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                view.setPadding(padding + bars.left, padding + bars.top, padding + bars.right, padding + bars.bottom);
                return insets;
            });
        } else {
            root.setFitsSystemWindows(true);
            getWindow().setStatusBarColor(PAPER);
            getWindow().setNavigationBarColor(PAPER);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            int lightBars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(lightBars, lightBars);
        }
        root.requestApplyInsets();
    }

    private TextView heading(String value) {
        TextView view = text(value, 30, INK);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(15), 0, dp(10));
        return view;
    }

    private TextView message(String value) {
        TextView view = text(value, 15, MUTED);
        view.setPadding(0, dp(5), 0, dp(7));
        return view;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button action(String label, boolean emphasized, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTextColor(emphasized ? PAPER : INK);
        button.setBackground(background(emphasized ? INK : 0xffeef1f3, 12));
        button.setMinHeight(dp(54));
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(5), 0, dp(5));
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onBackPressed() {
        if (collectionOpen && store.primary() != null) showPrimary();
        else if (!collectionOpen) showCollection();
        else super.onBackPressed();
    }
}
