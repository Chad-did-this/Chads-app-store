package com.chad.securitycamera.recording;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import com.chad.securitycamera.R;
import com.chad.securitycamera.camera.CameraSegment;
import com.chad.securitycamera.camera.CaptureProfile;
import com.chad.securitycamera.camera.ResolutionOptions;
import com.chad.securitycamera.health.DeviceHealth;
import com.chad.securitycamera.health.ThermalPolicy;
import com.chad.securitycamera.screens.MainActivity;
import com.chad.securitycamera.storage.ClipStore;
import com.chad.securitycamera.storage.StoragePolicy;

public final class RecordingService extends Service implements CameraSegment.Listener {
    public static final String START = "com.chad.securitycamera.START";
    public static final String STOP = "com.chad.securitycamera.STOP";
    public static final String HEIGHT = "height";
    public static final String LIMIT = "limit";
    public static final String FRONT = "front";
    private static final String CHANNEL = "recording";
    private static final int NOTICE = 101;
    private static final long SEGMENT_MS = 120000;
    private static volatile RecordingStatus status = new RecordingStatus(false, "Idle", "");

    public static RecordingStatus status() { return status; }

    private HandlerThread thread;
    private Handler worker;
    private PowerManager.WakeLock wakeLock;
    private ClipStore clips;
    private CaptureProfile profile;
    private CameraSegment segment;
    private long budget;
    private int height;
    private boolean front;
    private boolean active;
    private boolean paused;
    private boolean foreground;
    private final Runnable rotation = () -> {
        if (active && !paused) rotate(segment);
    };

    private final Runnable monitor = new Runnable() {
        @Override public void run() {
            if (!active) return;

            try {
                DeviceHealth health = DeviceHealth.read(RecordingService.this);
                ThermalPolicy.Decision decision = ThermalPolicy.decide(
                        health.temperature, health.thermalStatus, health.healthy, paused);

                if (decision == ThermalPolicy.Decision.STOP || (health.percent >= 0 && health.percent <= 5)) {
                    stopRecording("Stopped: thermal, battery or sensor warning. Inspect the phone before restarting.");
                    return;
                }

                if (decision == ThermalPolicy.Decision.PAUSE) {
                    if (!paused) {
                        paused = true;
                        finishSegment();
                    }
                    publish(true, "Cooling pause — camera released");
                } else if (paused || segment == null) {
                    paused = false;
                    openSegment();
                }
                if (active) worker.postDelayed(this, 5000);
            } catch (Exception e) {
                stopRecording("Stopped: " + e.getMessage());
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        thread = new HandlerThread("Camera recording");
        thread.start();
        worker = new Handler(thread.getLooper());
        clips = new ClipStore(this);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "Security camera recording", NotificationManager.IMPORTANCE_LOW));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();

        if (STOP.equals(action)) {
            worker.post(() -> stopRecording("Stopped by you"));
            return START_NOT_STICKY;
        }

        if (!START.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!foreground) {
            try {
                startForeground(NOTICE, notification("Preparing camera"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
                foreground = true;
                status = new RecordingStatus(true, "Preparing camera", "");
            } catch (RuntimeException e) {
                status = new RecordingStatus(false, "Cannot start camera service: " + e.getClass().getSimpleName(), "");
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        int selected = intent.getIntExtra(HEIGHT, 320);
        int limit = intent.getIntExtra(LIMIT, 1024);
        boolean selectedFront = intent.getBooleanExtra(FRONT, false);
        worker.post(() -> begin(selected, limit, selectedFront));
        return START_NOT_STICKY;
    }

    private void begin(int selected, int limit, boolean selectedFront) {
        if (active) return;
        active = true;
        paused = false;
        profile = null;
        height = ResolutionOptions.normalize(selected);
        front = selectedFront;

        try {
            budget = StoragePolicy.limitBytes(limit);
            clips.cleanInterrupted();
            PowerManager power = getSystemService(PowerManager.class);
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SecurityCamera:Recording");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
            monitor.run();
        } catch (Exception e) {
            stopRecording("Unable to start: " + e.getMessage());
        }
    }

    private void openSegment() throws Exception {
        if (!active || paused || segment != null) return;

        clips.makeRoom(budget, StoragePolicy.SEGMENT_MAX);

        if (profile == null) {
            publish(true, "Selecting low-power camera mode");
            profile = CaptureProfile.select(getSystemService(CameraManager.class), height, front);
        }

        segment = new CameraSegment(this, worker, profile, clips.newPartial(front), this);
        publish(true, "Opening camera");
        segment.start();
    }

    @Override public void started(CameraSegment current) {
        if (active && current == segment) {
            publish(true, "Recording • screen can be off");
            worker.removeCallbacks(rotation);
            worker.postDelayed(rotation, SEGMENT_MS);
        }
    }

    @Override public void rotate(CameraSegment current) {
        if (!active || current == null || current != segment) return;

        try {
            boolean saved = finishSegment();
            if (!saved) {
                stopRecording("Stopped: recording segment could not be finalized");
                return;
            }
            worker.removeCallbacks(monitor);
            monitor.run();
        } catch (Exception e) {
            stopRecording("Stopped: " + e.getMessage());
        }
    }

    @Override public void failed(CameraSegment current, String reason) {
        if (current == segment) stopRecording(reason);
    }

    private boolean finishSegment() {
        worker.removeCallbacks(rotation);
        CameraSegment old = segment;
        segment = null;
        if (old == null) return false;
        return clips.finish(old.file, old.close());
    }

    private void stopRecording(String message) {
        active = false;
        paused = false;
        worker.removeCallbacks(monitor);
        finishSegment();

        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
        publish(false, message);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void publish(boolean running, String message) {
        status = new RecordingStatus(running, message, profile == null ? "" : "Camera: " + (front ? "Front" : "Rear") + "\nTarget: " + height + "p\nRecording mode: " + profile.description());
        if (running) {
            getSystemService(NotificationManager.class).notify(NOTICE, notification(message));
        }
    }

    private Notification notification(String message) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecordingService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.camera_icon)
                .setContentTitle("Security Camera")
                .setContentText(message)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_pause, "Stop camera", stop).build())
                .build();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        worker.post(() -> {
            worker.removeCallbacks(monitor);
            worker.removeCallbacks(rotation);
            finishSegment();
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
            if (active) publish(false, "Recording service stopped by Android");
            active = false;
            thread.quitSafely();
        });
        super.onDestroy();
    }
}
