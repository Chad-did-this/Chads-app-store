package com.chad.securitycamera.camera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.view.Surface;
import com.chad.securitycamera.storage.StoragePolicy;
import java.io.File;
import java.util.Collections;

public final class CameraSegment {
    public interface Listener {
        void started(CameraSegment segment);
        void rotate(CameraSegment segment);
        void failed(CameraSegment segment, String reason);
    }

    private final Context context;
    private final Handler worker;
    private final CaptureProfile profile;
    private final Listener listener;
    public final File file;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private MediaRecorder recorder;
    private boolean closed;
    private boolean recording;

    private final Runnable timeout = () -> fail("Camera setup timed out");

    public CameraSegment(Context context, Handler worker, CaptureProfile profile,
                         File file, Listener listener) {
        this.context = context;
        this.worker = worker;
        this.profile = profile;
        this.file = file;
        this.listener = listener;
    }

    @SuppressLint("MissingPermission")
    public void start() {
        try {
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(context) : new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(profile.size.getWidth(), profile.size.getHeight());
            recorder.setVideoFrameRate(profile.fps.getUpper());
            recorder.setVideoEncodingBitRate(profile.bitrate);
            recorder.setOrientationHint(profile.orientation);
            recorder.setOutputFile(file.getAbsolutePath());
            recorder.setMaxFileSize(StoragePolicy.SEGMENT_MAX);
            recorder.setOnErrorListener((r, what, extra) ->
                    worker.post(() -> fail("Video recorder error: " + what)));
            recorder.setOnInfoListener((r, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED ||
                        what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    worker.post(() -> { if (!closed) listener.rotate(this); });
                }
            });
            recorder.prepare();

            CameraManager manager = context.getSystemService(CameraManager.class);
            worker.postDelayed(timeout, 15000);
            manager.openCamera(profile.cameraId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    if (closed) {
                        device.close();
                        return;
                    }
                    camera = device;
                    configure();
                }

                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    fail("Camera disconnected");
                }

                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                    fail("Camera error: " + error);
                }
            }, worker);
        } catch (Exception e) {
            fail("Camera setup failed: " + e.getClass().getSimpleName());
        }
    }

    private void configure() {
        try {
            Surface output = recorder.getSurface();
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            request.addTarget(output);
            request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, profile.fps);

            camera.createCaptureSession(Collections.singletonList(output),
                    new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession configured) {
                    if (closed) {
                        configured.close();
                        return;
                    }
                    session = configured;
                    try {
                        session.setRepeatingRequest(request.build(), null, worker);
                        recorder.start();
                        recording = true;
                        worker.removeCallbacks(timeout);
                        listener.started(CameraSegment.this);
                    } catch (Exception e) {
                        fail("Camera cannot record the selected mode");
                    }
                }

                @Override public void onConfigureFailed(CameraCaptureSession configured) {
                    configured.close();
                    fail("Camera rejected the selected capture mode");
                }
            }, worker);
        } catch (Exception e) {
            fail("Unable to configure camera capture");
        }
    }

    private void fail(String message) {
        if (!closed) listener.failed(this, message);
    }

    public boolean close() {
        if (closed) return false;
        closed = true;
        worker.removeCallbacks(timeout);
        boolean valid = false;

        if (session != null) {
            try { session.stopRepeating(); } catch (Exception ignored) {}
        }

        if (recorder != null && recording) {
            try {
                recorder.stop();
                valid = true;
            } catch (RuntimeException ignored) {
            }
        }

        if (session != null) {
            session.close();
            session = null;
        }

        if (camera != null) {
            camera.close();
            camera = null;
        }

        if (recorder != null) {
            recorder.release();
            recorder = null;
        }

        recording = false;
        return valid;
    }
}
