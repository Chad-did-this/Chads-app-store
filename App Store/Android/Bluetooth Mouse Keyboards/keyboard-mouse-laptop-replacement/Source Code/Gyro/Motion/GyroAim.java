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



    private final SensorManager sensors;
    private final BluetoothMouse mouse;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SensorWorker worker = new SensorWorker();
    private final AimMath aim = new AimMath();
    private final TiltFallback tilt = new TiltFallback();
    private final RotationVectorMotion rotation = new RotationVectorMotion();
    private Sensor active;
    private boolean running, enabled, topEdge, invertX, invertY;
    private double sensitivity = 900;
    private double deadZone = 0.003;
    private long lastReading, lastStatus;
    private long registrationTime;
    private volatile long sensorGeneration;
    private int sourceIndex;
    private int sensorReadings;
    private int generatedMoves;
    private int requestedSource = -1;
    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            checkSensors();
        }
    };

    private synchronized void checkSensors() {
            if (!running) return;
            long now = SystemClock.elapsedRealtime();
            if (active != null && now - lastReading > 2500) {
                publish(SensorSources.name(active) + ": no readings; trying another sensor");
                unregister();
                registerNext();
            } else if (active == null) {
                publish("No motion readings. Check Sensors off or select a different source.");
            }
            handler.postDelayed(watchdog, 500);
    }





    public GyroAim(Context context, BluetoothMouse mouse, Listener listener) {
        this.mouse = mouse;
        this.listener = listener;
        sensors = context.getSystemService(SensorManager.class);
    }





    public synchronized void start() {
        if (running) return;
        running = true;
        sourceIndex = 0;
        sensorReadings = generatedMoves = 0;
        registerNext();
        handler.postDelayed(watchdog, 500);
    }





    private boolean registerNext() {
        if (sensors == null) return false;
        while (sourceIndex < SensorSources.TYPES.length) {
            int type = SensorSources.TYPES[sourceIndex++];
            if (requestedSource >= 0 && type != requestedSource) continue;
            Sensor candidate = sensors.getDefaultSensor(type);
            if (candidate == null) continue;
            active = candidate;
            registrationTime = SystemClock.elapsedRealtimeNanos();
            sensorGeneration++;
            lastReading = SystemClock.elapsedRealtime();
            lastStatus = 0;
            resetMotion();
            try {
                if (sensors.registerListener(this, candidate, 7000, 0, worker.handler())) {
                    publish(SensorSources.name(active) + ": waiting for readings");
                    return true;
                }
            } catch (RuntimeException ignored) {}
            active = null;
        }
        publish("No supported sensor delivering readings");
        return false;
    }





    public synchronized void selectSource(int type) {
        if (requestedSource == type && active != null) return;
        requestedSource = type;
        if (!running) return;
        unregister();
        sourceIndex = 0;
        sensorReadings = generatedMoves = 0;
        registerNext();
    }





    public synchronized void enable(boolean value) {
        if (enabled == value) return;
        enabled = value;
        resetMotion();
    }





    private void resetMotion() {
        aim.reset();

        tilt.reset();
        rotation.reset();
        mouse.discardMotion();
    }





    private void unregister() {
        sensorGeneration++;
        if (sensors != null) sensors.unregisterListener(this);
        active = null;
        resetMotion();
    }





    public synchronized void stop() {
        if (!running && !enabled) return;
        running = false;
        enabled = false;
        handler.removeCallbacks(watchdog);
        unregister();
    }





    public synchronized void configure(double speed, double threshold, boolean top, boolean x, boolean y) {
        sensitivity = speed;
        deadZone = threshold;
        topEdge = top;
        invertX = x;
        invertY = y;
        resetMotion();
    }





    @Override public synchronized void onSensorChanged(SensorEvent event) {
        if (!running || active == null || event.sensor != active
                || event.timestamp < registrationTime || event.values.length < 3) return;

        long processingStarted = System.nanoTime();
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
            int[] delta = aim.update(x, y, z, event.timestamp, sensitivity, deadZone, topEdge, invertX, invertY);
            if (delta[0] != 0 || delta[1] != 0) {
                generatedMoves++;
                mouse.move(delta[0], delta[1]);
            }
        } else {
            aim.reset();
        }

        if (enabled && mouse.connected()) mouse.noteInput("Gyro", event.timestamp, System.nanoTime()-processingStarted);

        if (lastReading - lastStatus >= 1000) {
            lastStatus = lastReading;
            publish(String.format(java.util.Locale.US,
                "%s | %d readings | %d moves\nX %.3f  Y %.3f  Z %.3f\n%s",
                SensorSources.name(active), sensorReadings, generatedMoves, x, y, z, mouse.reportStatus()));
        }
    }





    private void publish(String message) {
        if (Looper.myLooper()==Looper.getMainLooper()) listener.changed(message);
        else {
            long generation = sensorGeneration;
            handler.post(() -> { if (generation == sensorGeneration) listener.changed(message); });
        }
    }



    public synchronized void close() {
        stop();
        handler.removeCallbacksAndMessages(null);
        worker.close();
    }



    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
