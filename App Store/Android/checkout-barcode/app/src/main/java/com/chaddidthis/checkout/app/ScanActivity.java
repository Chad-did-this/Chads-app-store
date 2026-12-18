package com.chaddidthis.checkout.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;
import android.util.Size;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.chaddidthis.checkout.barcode.CameraBarcodeReader;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.zxing.Result;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ScanActivity extends ComponentActivity {
    public static final String RESULT_VALUE = "barcode_value";
    public static final String RESULT_FORMAT = "barcode_format";

    private PreviewView previewView;
    private TextView status;
    private Button retry;
    private ActivityResultLauncher<String> permissionRequest;
    private ProcessCameraProvider cameraProvider;
    private ImageAnalysis analysis;
    private ExecutorService readerExecutor;
    private final AtomicBoolean found = new AtomicBoolean(false);
    private boolean starting;
    private long lastFrame;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        readerExecutor = Executors.newSingleThreadExecutor();
        permissionRequest = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) startCamera();
            else showError("Camera access is needed to scan. Tap Retry to grant access, or return and import an image.");
        });
        createScreen();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            permissionRequest.launch(Manifest.permission.CAMERA);
        }
    }

    private void createScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(23, 34, 44));
        int padding = dp(16);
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
        }

        Button back = new Button(this);
        back.setText("‹ Back");
        back.setAllCaps(false);
        back.setOnClickListener(view -> finish());
        root.addView(back, new LinearLayout.LayoutParams(-2, dp(50)));

        previewView = new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new LinearLayout.LayoutParams(-1, 0, 1));

        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setPadding(dp(8), dp(16), dp(8), dp(16));
        status.setText("Opening camera…");
        root.addView(status);

        retry = new Button(this);
        retry.setText("Retry camera");
        retry.setAllCaps(false);
        retry.setVisibility(android.view.View.GONE);
        retry.setOnClickListener(view -> {
            retry.setVisibility(android.view.View.GONE);
            status.setText("Opening camera…");
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                permissionRequest.launch(Manifest.permission.CAMERA);
            }
        });
        root.addView(retry);

        setContentView(root);
        root.requestApplyInsets();
    }

    private void startCamera() {
        if (starting || isFinishing() || isDestroyed()) return;

        starting = true;
        retry.setVisibility(android.view.View.GONE);
        status.setText("Opening camera…");

        ListenableFuture<ProcessCameraProvider> future;
        try {
            future = ProcessCameraProvider.getInstance(this);
        } catch (RuntimeException exception) {
            starting = false;
            showError("Camera unavailable. Try again or import an image.");
            return;
        }

        future.addListener(() -> {
            starting = false;
            if (isFinishing() || isDestroyed()) return;
            try {
                cameraProvider = future.get();
                CameraSelector selector;
                if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    selector = CameraSelector.DEFAULT_BACK_CAMERA;
                } else if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    selector = CameraSelector.DEFAULT_FRONT_CAMERA;
                } else {
                    showError("No available camera. Return and import an image.");
                    return;
                }

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                if (analysis != null) analysis.clearAnalyzer();
                analysis = new ImageAnalysis.Builder()
                    .setTargetResolution(new Size(1280, 720))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build();
                CameraBarcodeReader reader = new CameraBarcodeReader();
                analysis.setAnalyzer(readerExecutor, frame -> {
                    try {
                        long now = SystemClock.elapsedRealtime();
                        if (found.get() || now - lastFrame < 150) return;
                        lastFrame = now;
                        Result result = reader.read(frame);
                        if (result != null && found.compareAndSet(false, true)) {
                            runOnUiThread(() -> returnBarcode(result));
                        }
                    } catch (RuntimeException exception) {
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) status.setText("Could not read this frame. Keep the barcode in view.");
                        });
                    } finally {
                        frame.close();
                    }
                });

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, selector, preview, analysis);
                status.setText("Hold the barcode inside the camera view");
                previewView.getPreviewStreamState().removeObservers(this);
                previewView.getPreviewStreamState().observe(this, stream -> {
                    if (stream == PreviewView.StreamState.STREAMING && retry.getVisibility() != android.view.View.VISIBLE) {
                        status.setText("Point camera at the barcode");
                    }
                });

            } catch (Exception exception) {
                if (analysis != null) analysis.clearAnalyzer();
                if (cameraProvider != null) cameraProvider.unbindAll();
                showError("Camera could not start. Try again or import an image.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void returnBarcode(Result result) {
        if (isFinishing() || isDestroyed()) return;
        Intent reply = new Intent();
        reply.putExtra(RESULT_VALUE, result.getText());
        reply.putExtra(RESULT_FORMAT, result.getBarcodeFormat().name());
        setResult(RESULT_OK, reply);
        finish();
    }

    private void showError(String message) {
        status.setText(message);
        retry.setVisibility(android.view.View.VISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        if (analysis != null) analysis.clearAnalyzer();
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (readerExecutor != null) readerExecutor.shutdown();
        super.onDestroy();
    }
}
