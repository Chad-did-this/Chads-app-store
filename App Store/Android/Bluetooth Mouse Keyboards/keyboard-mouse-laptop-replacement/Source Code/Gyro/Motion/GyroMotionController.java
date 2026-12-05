package com.chad.laptopreplacement.motion;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class GyroMotionController implements SensorEventListener {
    public interface Listener {
        void changed(String message);
    }

    final SensorManager sensors;
    final BluetoothMouseAndKeyboardController mouse;
    final Listener listener;
    final Handler handler = new Handler(Looper.getMainLooper());
    final GyroSensorProcessingThread worker = new GyroSensorProcessingThread();
    final GyroAngularVelocityToCursorMovement aim = new GyroAngularVelocityToCursorMovement();
    final GravityBasedTiltMotionFallback tilt = new GravityBasedTiltMotionFallback();
    final RotationVectorToAngularVelocity rotation = new RotationVectorToAngularVelocity();
    Sensor active;
    boolean running, enabled, topEdge, invertX, invertY;
    double sensitivity = 900;
    double deadZone = 0.003;
    long lastReading, lastStatus;
    long registrationTime;
    volatile long sensorGeneration;
    int sourceIndex;
    int sensorReadings;
    int generatedMoves;
    int requestedSource = -1;
    final Runnable watchdog = new Runnable() {
        @Override public void run() {
            checkSensors();
        }
    };

    private synchronized void checkSensors() { GyroSensorRegistrationAndWatchdog.checkSensors(this); }

    public GyroMotionController(Context context, BluetoothMouseAndKeyboardController mouse, Listener listener) {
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

    boolean registerNext() { return GyroSensorRegistrationAndWatchdog.registerNext(this); }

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

    void resetMotion() {
        aim.reset();

        tilt.reset();
        rotation.reset();
        mouse.discardMotion();
    }

    void unregister() { GyroSensorRegistrationAndWatchdog.unregister(this); }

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

    @Override public synchronized void onSensorChanged(SensorEvent event) { GyroSensorReadingProcessor.process(this,event); }

    void publish(String message) {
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
