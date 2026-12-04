package com.chad.securitycamera.screens;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import com.chad.securitycamera.health.DeviceHealth;
import com.chad.securitycamera.camera.ResolutionOptions;
import com.chad.securitycamera.recording.RecordingService;
import com.chad.securitycamera.recording.RecordingStatus;
import com.chad.securitycamera.storage.ClipStore;
import com.chad.securitycamera.storage.StoragePolicy;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int INK = 0xffedf5ff;
    private static final int MINT = 0xff77e7be;
    private static final int MUTED = 0xffa8bbce;
    private static final int EXPORT = 20;
    private static final int[] STORAGE_LIMITS = {250, 1024, 4096};
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter
            .ofPattern("uuuu-MM-dd_HH-mm-ss", Locale.US).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter
            .ofPattern("MMM d, uuuu • h:mm:ss a", Locale.US);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService exporter = Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private LinearLayout list;
    private TextView state;
    private TextView health;
    private TextView usage;
    private Button start;
    private Button stop;
    private Spinner camera;
    private Spinner resolution;
    private Spinner limit;
    private ClipStore clips;
    private File pendingExport;
    private File[] displayedRecordings = new File[0];
    private final Runnable update = new Runnable() {
        @Override public void run() {
            renderStatus();
            ui.postDelayed(this, 2000);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        clips = new ClipStore(this);
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.setBackgroundColor(0xff101925);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        scroll.addView(root);
        add(label("SECURITY CAMERA", 26, INK));
        add(label("Low-power local recording", 14, MINT));
        state = label("", 18, INK);
        add(state);
        health = label("", 15, MUTED);
        add(health);
        usage = label("", 15, MUTED);
        add(usage);
        add(label("1 GB = 1,000 MB\n1 MB = 1,000 KB\n1 KB = 1,000 bytes", 13, MUTED));

        add(label("Camera", 16, INK));
        camera = choices(new String[]{"Rear camera", "Front camera"});
        camera.setSelection(getPreferences(MODE_PRIVATE).getBoolean("frontCamera", false) ? 1 : 0);
        add(camera);

        add(label("Target capture resolution", 16, INK));
        resolution = choices(ResolutionOptions.labels());
        int oldHeight = getPreferences(MODE_PRIVATE).getInt("resolution", 0) == 1 ? 240 : 320;
        int savedHeight = getPreferences(MODE_PRIVATE).getInt("resolutionHeight", oldHeight);
        resolution.setSelection(ResolutionOptions.indexOf(savedHeight));
        add(resolution);
        add(label("Rolling storage limit", 16, INK));
        String[] storageLabels = new String[STORAGE_LIMITS.length];
        for (int i = 0; i < STORAGE_LIMITS.length; i++) {
            storageLabels[i] = formatSize(StoragePolicy.limitBytes(STORAGE_LIMITS[i]));
        }
        limit = choices(storageLabels);
        limit.setSelection(Math.max(0, Math.min(2, getPreferences(MODE_PRIVATE).getInt("limit", 1))));
        add(limit);
        add(label("Targets 5 FPS and the selected resolution. Uses a supported native camera mode (480p maximum). If 100p or 144p is unavailable, the selected hardware resolution may be higher. The actual capture profile appears above.", 13, MUTED));
        add(label("No microphone, network access or cloud. Keep the phone ventilated. Record only where you have permission. Oldest clips are automatically deleted when space is needed.", 13, MUTED));
        start = button("Start recording", this::requestStart);
        stop = button("Stop recording", this::requestStop);
        add(start);
        add(stop);
        add(label("Recordings", 20, INK));
        add(label("Completed clips are saved every two minutes and appear here automatically, even while recording continues.", 13, MUTED));
        add(button("Refresh recordings", this::renderClips));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        add(list);
        setContentView(scroll);
        renderClips();
        renderStatus();
    }

    @Override protected void onResume() {
        super.onResume();
        ui.removeCallbacks(update);
        ui.post(update);
    }

    @Override protected void onPause() {
        ui.removeCallbacks(update);
        super.onPause();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacks(update);
        exporter.shutdown();
        super.onDestroy();
    }

    private void requestStart() {
        if (RecordingService.status().active) return;

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
            return;
        }

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            return;
        }

        if (!getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()) {
            toast("Enable notifications before recording.");
            return;
        }

        new AlertDialog.Builder(this).setTitle("Start security camera?")
                .setMessage("The " + (camera.getSelectedItemPosition() == 1 ? "front" : "rear") + " camera will record locally in two-minute clips, with no sound. The screen may be turned off. The oldest recordings will be deleted as space is needed. A visible notification stops recording.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Start", (dialog, which) -> launchRecording())
                .show();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) requestStart();
        else toast("Required recording permission was not granted.");
    }

    private void launchRecording() {
        int selected = ResolutionOptions.heightAt(resolution.getSelectedItemPosition());
        int storage = limit.getSelectedItemPosition();
        boolean front = camera.getSelectedItemPosition() == 1;
        getPreferences(MODE_PRIVATE).edit().putInt("resolutionHeight", selected).putInt("limit", storage)
                .putBoolean("frontCamera", front).apply();

        try {
            startForegroundService(new Intent(this, RecordingService.class)
                    .setAction(RecordingService.START)
                    .putExtra(RecordingService.HEIGHT, selected)
                    .putExtra(RecordingService.FRONT, front)
                    .putExtra(RecordingService.LIMIT, STORAGE_LIMITS[storage]));
        } catch (RuntimeException e) {
            toast("Unable to start camera: " + e.getClass().getSimpleName());
        }
    }

    private void requestStop() {
        if (!RecordingService.status().active) return;
        startService(new Intent(this, RecordingService.class).setAction(RecordingService.STOP));
    }

    private void renderStatus() {
        RecordingStatus current = RecordingService.status();
        state.setText(current.message + (current.profile.isEmpty() ? "" : "\n" + current.profile));
        try {
            health.setText(DeviceHealth.read(this).description());
        } catch (RuntimeException e) {
            health.setText("Device health information unavailable");
        }
        File[] recordings = clips.clips();
        long savedBytes = 0;
        for (File file : recordings) savedBytes += file.length();
        usage.setText("Saved recordings: " + recordings.length + "\nTotal size: " + formatSize(savedBytes));
        start.setEnabled(!current.active);
        stop.setEnabled(current.active);
        camera.setEnabled(!current.active);
        resolution.setEnabled(!current.active);
        limit.setEnabled(!current.active);
        if (!Arrays.equals(displayedRecordings, recordings)) renderClips(recordings);
    }

    private void renderClips() {
        renderClips(clips.clips());
    }

    private void renderClips(File[] recordings) {
        displayedRecordings = recordings;
        list.removeAllViews();
        if (recordings.length == 0) list.addView(label("No completed clips yet.", 14, MUTED));
        int count = 0;

        for (int i = recordings.length - 1; i >= 0 && count < 100; i--, count++) {
            File file = recordings[i];
            list.addView(label(recordingTime(file), 16, INK));
            String facing = file.getName().startsWith("_front_", 19) ? "Front camera" : "Rear camera";
            list.addView(label(facing + " • Size: " + formatSize(file.length()), 14, MUTED));
            LinearLayout actions = new LinearLayout(this);
            actions.addView(button("Play", () -> play(file)));
            actions.addView(button("Export", () -> selectExport(file)));
            actions.addView(button("Delete", () -> confirmDelete(file)));
            list.addView(actions);
        }
        if (recordings.length > 100) list.addView(label("Showing the newest 100 recordings.", 13, MUTED));
    }

    private static String recordingTime(File file) {
        String name = file.getName();
        if (name.length() >= 19) {
            try {
                return LocalDateTime.parse(name.substring(0, 19), FILE_TIME).format(DISPLAY_TIME);
            } catch (DateTimeParseException ignored) {
            }
        }
        return "Saved: " + Instant.ofEpochMilli(file.lastModified())
                .atZone(ZoneId.systemDefault()).format(DISPLAY_TIME);
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1_000_000_000L) return String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0);
        if (bytes >= 1_000_000L) return String.format(Locale.US, "%.2f MB", bytes / 1_000_000.0);
        if (bytes >= 1_000L) return String.format(Locale.US, "%.2f KB", bytes / 1_000.0);
        return bytes + " B";
    }

    private void play(File file) {
        if (!file.isFile()) { toast("Clip was deleted or overwritten."); renderClips(); return; }
        VideoView video = new VideoView(this);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Recording")
                .setView(video)
                .setPositiveButton("Close", null).create();
        dialog.setOnDismissListener(d -> video.stopPlayback());
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        video.setOnErrorListener((player, what, extra) -> {
            toast("Unable to play this recording");
            dialog.dismiss();
            return true;
        });
        dialog.show();
        video.getLayoutParams().height = dp(260);
        video.requestLayout();
        video.setVideoURI(Uri.fromFile(file));
        video.start();
    }

    private void confirmDelete(File file) {
        new AlertDialog.Builder(this).setTitle("Delete this clip?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> {
                    if (!file.delete()) toast("Clip is already gone or could not be deleted.");
                    renderClips();
                }).show();
    }

    private void selectExport(File file) {
        if (!file.isFile()) { toast("Clip was overwritten."); renderClips(); return; }
        pendingExport = file;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("video/mp4")
                .putExtra(Intent.EXTRA_TITLE, file.getName());
        startActivityForResult(intent, EXPORT);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != EXPORT) return;
        File source = pendingExport;
        pendingExport = null;
        if (result != RESULT_OK || data == null || data.getData() == null || source == null) return;
        Uri destination = data.getData();

        exporter.submit(() -> {
            try (FileInputStream input = new FileInputStream(source);
                 OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null) throw new java.io.IOException("Cannot open destination");
                byte[] buffer = new byte[65536];
                int n;
                while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
                output.flush();
                runOnUiThread(() -> toast("Recording exported"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Export failed; destination may be incomplete."));
            }
        });
    }

    private void add(android.view.View view) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(10);
        root.addView(view, p);
    }

    private Spinner choices(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
}
