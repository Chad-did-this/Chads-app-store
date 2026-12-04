package com.chad.securitycamera.camera;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaRecorder;
import android.util.Range;
import android.util.Size;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class CaptureProfile {
    public final String cameraId;
    public final Size size;
    public final Range<Integer> fps;
    public final int bitrate;
    public final int orientation;

    private CaptureProfile(String cameraId, Size size, Range<Integer> fps,
                           int bitrate, int orientation) {
        this.cameraId = cameraId;
        this.size = size;
        this.fps = fps;
        this.bitrate = bitrate;
        this.orientation = orientation;
    }

    public String description() {
        return size.getWidth() + " × " + size.getHeight() + " • " +
                fps.getLower() + "–" + fps.getUpper() +
                " FPS requested • " + bitrate / 1000 + " kbps H.264";
    }

    public static CaptureProfile select(CameraManager manager, int requestedHeight, boolean front) throws Exception {
        List<CaptureProfile> profiles = new ArrayList<>();
        MediaCodecInfo[] codecs = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();

        int requestedFacing = front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;

        for (String id : manager.getCameraIdList()) {
            CameraCharacteristics camera = manager.getCameraCharacteristics(id);
            Integer facing = camera.get(CameraCharacteristics.LENS_FACING);
            if (facing == null || facing != requestedFacing) continue;

            StreamConfigurationMap map = camera.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Range<Integer>[] ranges = camera.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if (map == null || ranges == null) continue;
            Size[] sizes = map.getOutputSizes(MediaRecorder.class);
            if (sizes == null) continue;
            Integer angle = camera.get(CameraCharacteristics.SENSOR_ORIENTATION);

            for (Size size : sizes) {
                int w = size.getWidth();
                int h = size.getHeight();
                if (w <= 0 || h <= 0 || w > 864 || h > 480 || w * h > 414720) continue;
                long duration = map.getOutputMinFrameDuration(MediaRecorder.class, size);

                for (Range<Integer> fps : ranges) {
                    int max = fps.getUpper();
                    if (max < 1 || max > 30) continue;
                    if (duration > 0 && 1_000_000_000.0 / duration + 0.5 < max) continue;
                    int requested = Math.min(450000, Math.max(100000, w * h * max / 8));
                    int bitrate = supportedBitrate(codecs, w, h, max, requested);
                    if (bitrate > 0) {
                        profiles.add(new CaptureProfile(id, size, fps, bitrate, angle == null ? 0 : angle));
                    }
                }
            }
        }

        if (profiles.isEmpty()) {
            throw new IOException("No " + (front ? "front" : "rear") + " camera mode at 480p or below with a compatible hardware H.264 encoder.");
        }

        profiles.sort(Comparator
                .comparingInt((CaptureProfile p) -> ResolutionOptions.preference(p.size.getHeight(), requestedHeight))
                .thenComparingInt(p -> Math.abs(p.fps.getUpper() - 5))
                .thenComparingInt(p -> p.fps.getLower())
                .thenComparingDouble(p -> Math.abs(p.size.getWidth() / (double)p.size.getHeight() - 16.0/9)));
        return profiles.get(0);
    }

    private static int supportedBitrate(MediaCodecInfo[] codecs, int w, int h, int fps, int desired) {
        for (MediaCodecInfo codec : codecs) {
            if (!codec.isEncoder() || !codec.isHardwareAccelerated()) continue;

            try {
                MediaCodecInfo.VideoCapabilities video = codec.getCapabilitiesForType("video/avc").getVideoCapabilities();
                if (video == null || !video.areSizeAndRateSupported(w, h, fps)) continue;
                Range<Integer> allowed = video.getBitrateRange();
                int actual = Math.max(allowed.getLower(), Math.min(desired, allowed.getUpper()));
                if (actual <= 500000) return actual;
            } catch (IllegalArgumentException ignored) {
            }
        }
        return -1;
    }
}
