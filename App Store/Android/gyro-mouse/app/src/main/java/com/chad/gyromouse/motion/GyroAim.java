package com.chad.gyromouse.motion;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import com.chad.gyromouse.connection.BluetoothMouse;

public final class GyroAim implements SensorEventListener {
    public interface Listener {
        void changed(String message);
    }

    private final SensorManager sensors;
    private final BluetoothMouse mouse;
    private final Listener listener;
    private final AimMath aim = new AimMath();
    private final TiltFallback tilt = new TiltFallback();
    private Sensor active;
    private boolean enabled, topEdge, invertX, invertY;
    private double sensitivity = 900;
    private double deadZone = 0.012;
    private long lastStatus;
    private int events, movement;

    public GyroAim(Context context, BluetoothMouse mouse, Listener listener) {
        this.mouse = mouse;
        this.listener = listener;
        sensors = context.getSystemService(SensorManager.class);
    }


    public boolean start() {
        if (active != null) return true;
        if (sensors == null) return false;

        for (int type : new int[]{Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER}) {
            Sensor candidate = sensors.getDefaultSensor(type);
            if (candidate != null && sensors.registerListener(this, candidate, 5000, 0)) {
                active = candidate;
                events = movement = 0;
                lastStatus = 0;
                listener.changed(sourceName() + ": waiting for readings");
                return true;
            }
        }

        listener.changed("No supported motion sensor");
        return false;
    }


    private String sourceName() {
        return active != null && active.getType() == Sensor.TYPE_GYROSCOPE ? "Gyroscope" : "Tilt sensor";
    }


    public void enable(boolean value) {
        enabled = value && active != null && mouse.connected();
        resetMotion();
    }


    private void resetMotion() {
        aim.reset();
        tilt.reset();
        mouse.discardMotion();
    }


    public void stop() {
        enable(false);
        if (active != null) sensors.unregisterListener(this);
        active = null;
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
        if (active == null || event.sensor != active || event.values.length < 3) return;
        events++;
        double x = event.values[0], y = event.values[1], z = event.values[2];

        if (active.getType() != Sensor.TYPE_GYROSCOPE) {
            double[] rate = tilt.update(x, y, z, event.timestamp);
            x = rate[0];
            y = rate[1];
            z = rate[2];
        }

        if (enabled && mouse.connected()) {
            int[] delta = aim.update(x, y, z, event.timestamp, sensitivity, deadZone, topEdge, invertX, invertY);
            if (delta[0] != 0 || delta[1] != 0) {
                movement++;
                mouse.move(delta[0], delta[1]);
            }
        } else {
            aim.reset();
        }

        if (event.timestamp - lastStatus >= 500_000_000L) {
            lastStatus = event.timestamp;
            listener.changed(sourceName() + " • " + events + " readings • " + movement + " moves");
        }
    }


    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
