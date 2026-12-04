package com.chad.gyromouse.motion;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.chad.gyromouse.connection.BluetoothMouse;

public final class GyroAim implements SensorEventListener {
    public interface Listener {
        void changed(String message);
    }

    private static final int[] SOURCES = {
        Sensor.TYPE_GYROSCOPE,
        Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
        Sensor.TYPE_GAME_ROTATION_VECTOR,
        Sensor.TYPE_ROTATION_VECTOR,
        Sensor.TYPE_GRAVITY,
        Sensor.TYPE_ACCELEROMETER
    };

    private final SensorManager sensors;
    private final BluetoothMouse mouse;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AimMath aim = new AimMath();
    private final RateAimMath rateAim = new RateAimMath();
    private boolean continuous;
    private final TiltFallback tilt = new TiltFallback();
    private final RotationVectorMotion rotation = new RotationVectorMotion();
    private Sensor active;
    private boolean running, enabled, topEdge, invertX, invertY;
    private double sensitivity = 900;
    private double deadZone = 0.003;
    private long lastReading, lastStatus;
    private int sourceIndex;
    private int sensorReadings;
    private int generatedMoves;
    private int requestedSource = -1;
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = SystemClock.elapsedRealtime();
            if (active != null && now - lastReading > 2500) {
                listener.changed(sourceName() + ": no readings; trying another sensor");
                unregister();
                registerNext();
            } else if (active == null) {
                listener.changed("No motion readings. Check Sensors off or select a different source.");
            }
            handler.postDelayed(this, 500);
        }
    };





    public GyroAim(Context context, BluetoothMouse mouse, Listener listener) {
        this.mouse = mouse;
        this.listener = listener;
        sensors = context.getSystemService(SensorManager.class);
    }





    public void start() {
        if (running) return;
        running = true;
        sourceIndex = 0;
        sensorReadings = generatedMoves = 0;
        registerNext();
        handler.postDelayed(watchdog, 500);
    }





    private boolean registerNext() {
        if (sensors == null) return false;
        while (sourceIndex < SOURCES.length) {
            int type = SOURCES[sourceIndex++];
            if (requestedSource >= 0 && type != requestedSource) continue;
            Sensor candidate = sensors.getDefaultSensor(type);
            if (candidate == null) continue;
            active = candidate;
            lastReading = SystemClock.elapsedRealtime();
            lastStatus = 0;
            resetMotion();
            try {
                if (sensors.registerListener(this, candidate, 10000, 0, handler)) {
                    listener.changed(sourceName() + ": waiting for readings");
                    return true;
                }
            } catch (RuntimeException ignored) {}
            active = null;
        }
        listener.changed("No supported sensor delivering readings");
        return false;
    }





    public void selectSource(int type) {
        if (requestedSource == type && active != null) return;
        requestedSource = type;
        if (!running) return;
        unregister();
        sourceIndex = 0;
        sensorReadings = generatedMoves = 0;
        registerNext();
    }





    private String sourceName() {
        if (active == null) return "No sensor";
        switch (active.getType()) {
            case Sensor.TYPE_GYROSCOPE: return "Gyroscope";
            case Sensor.TYPE_GYROSCOPE_UNCALIBRATED: return "Raw gyroscope";
            case Sensor.TYPE_GAME_ROTATION_VECTOR: return "Game rotation sensor";
            case Sensor.TYPE_ROTATION_VECTOR: return "Rotation sensor";
            default: return "Tilt only (cannot sense all turns)";
        }
    }





    public void setContinuous(boolean value) {
        if (continuous == value) return;
        continuous = value;
        resetMotion();
    }





    public void enable(boolean value) {
        enabled = value;
        resetMotion();
    }





    private void resetMotion() {
        aim.reset();
        rateAim.reset();
        tilt.reset();
        rotation.reset();
        mouse.discardMotion();
    }





    private void unregister() {
        if (sensors != null) sensors.unregisterListener(this);
        active = null;
        resetMotion();
    }





    public void stop() {
        running = false;
        enabled = false;
        handler.removeCallbacks(watchdog);
        unregister();
    }





    public void configure(double speed, double threshold, boolean top, boolean x, boolean y) {
        sensitivity = speed;
        deadZone = threshold;
        topEdge = top;
        invertX = x;
        invertY = y;
        resetMotion();
    }





    @Override public void onSensorChanged(SensorEvent event) {
        if (!running || active == null || event.sensor.getType() != active.getType()
                || event.values.length < 3) return;

        lastReading = SystemClock.elapsedRealtime();
        sensorReadings++;
        double x = event.values[0], y = event.values[1], z = event.values[2];
        int type = active.getType();

        if (type == Sensor.TYPE_GAME_ROTATION_VECTOR || type == Sensor.TYPE_ROTATION_VECTOR) {
            float[] q = new float[4];
            SensorManager.getQuaternionFromVector(q, event.values);
            double[] rate = rotation.update(q[0], q[1], q[2], q[3], event.timestamp);
            x = rate[0];
            y = rate[1];
            z = rate[2];
        } else if (type == Sensor.TYPE_GRAVITY || type == Sensor.TYPE_ACCELEROMETER) {
            double[] rate = tilt.update(x, y, z, event.timestamp);
            x = rate[0];
            y = rate[1];
            z = rate[2];
        }

        if (enabled && mouse.connected()) {
            int[] delta = continuous
                    ? rateAim.update(x, y, z, event.timestamp, sensitivity, deadZone, topEdge, invertX, invertY)
                    : aim.update(x, y, z, event.timestamp, sensitivity, deadZone, topEdge, invertX, invertY);
            if (delta[0] != 0 || delta[1] != 0) {
                generatedMoves++;
                mouse.move(delta[0], delta[1]);
            }
        } else {
            aim.reset();
            rateAim.reset();
        }

        if (lastReading - lastStatus >= 250) {
            lastStatus = lastReading;
            listener.changed(String.format(java.util.Locale.US,
                "%s | %d readings | %d moves\nX %.3f  Y %.3f  Z %.3f\n%s",
                sourceName(), sensorReadings, generatedMoves, x, y, z, mouse.reportStatus()));
        }
    }





    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
