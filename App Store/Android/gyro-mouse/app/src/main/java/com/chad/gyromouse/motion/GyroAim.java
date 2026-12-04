package com.chad.gyromouse.motion;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import com.chad.gyromouse.connection.BluetoothMouse;

public final class GyroAim implements SensorEventListener {
    private final SensorManager sensors;
    private final Sensor rotation;
    private final BluetoothMouse mouse;
    private final AimMath aim = new AimMath();
    private final float[] matrix = new float[9];
    private boolean enabled, listening, topEdge, invertX, invertY;
    private double sensitivity = 900;
    private double deadZone = 0.012;

    public GyroAim(Context context, BluetoothMouse mouse) {
        this.mouse = mouse;
        sensors = context.getSystemService(SensorManager.class);
        rotation = sensors == null || sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) == null
                ? null : sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
    }


    public boolean available() {
        return rotation != null;
    }


    public boolean start() {
        if (!available()) return false;
        if (!listening) listening = sensors.registerListener(this, rotation, 5000, 0);
        return listening;
    }


    public void enable(boolean value) {
        enabled = value && listening && mouse.connected();
        aim.reset();
        mouse.discardMotion();
    }


    public void stop() {
        enable(false);
        if (listening) sensors.unregisterListener(this);
        listening = false;
    }


    public void configure(double speed, double threshold, boolean top, boolean x, boolean y) {
        sensitivity = speed;
        deadZone = threshold;
        topEdge = top;
        invertX = x;
        invertY = y;
        aim.reset();
        mouse.discardMotion();
    }


    @Override public void onSensorChanged(SensorEvent event) {
        if (!enabled || !mouse.connected()) {
            aim.reset();
            return;
        }

        SensorManager.getRotationMatrixFromVector(matrix, event.values);
        int column = topEdge ? 1 : 2;
        int sign = topEdge ? 1 : -1;
        int[] delta = aim.update(sign * matrix[column], sign * matrix[3 + column],
                sign * matrix[6 + column], event.timestamp, sensitivity, deadZone, invertX, invertY);
        mouse.move(delta[0], delta[1]);
    }


    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
