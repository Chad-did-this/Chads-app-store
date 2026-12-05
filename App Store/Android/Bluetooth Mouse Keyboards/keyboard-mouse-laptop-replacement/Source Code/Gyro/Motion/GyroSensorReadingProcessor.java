package com.chad.laptopreplacement.motion;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorManager;
import android.os.SystemClock;

final class GyroSensorReadingProcessor {
    static void process(GyroMotionController owner,SensorEvent event) {
        if (!owner.running || owner.active == null || event.sensor != owner.active
                || event.timestamp < owner.registrationTime || event.values.length < 3) return;

        long processingStarted = System.nanoTime();
        owner.lastReading = SystemClock.elapsedRealtime();
        owner.sensorReadings++;
        double x = event.values[0], y = event.values[1], z = event.values[2];
        int type = owner.active.getType();

        if (type == Sensor.TYPE_GAME_ROTATION_VECTOR || type == Sensor.TYPE_ROTATION_VECTOR) {
            float[] q = new float[4];
            SensorManager.getQuaternionFromVector(q, event.values);
            double[] rate = owner.rotation.update(q[0], q[1], q[2], q[3], event.timestamp);
            x = rate[0];
            y = rate[1];
            z = rate[2];
        } else if (type == Sensor.TYPE_GRAVITY || type == Sensor.TYPE_ACCELEROMETER) {
            double[] rate = owner.tilt.update(x, y, z, event.timestamp);
            x = rate[0];
            y = rate[1];
            z = rate[2];
        }

        if (owner.enabled && owner.mouse.connected()) {
            int[] delta = owner.aim.update(x, y, z, event.timestamp, owner.sensitivity, owner.deadZone, owner.topEdge, owner.invertX, owner.invertY);
            if (delta[0] != 0 || delta[1] != 0) {
                owner.generatedMoves++;
                owner.mouse.move(delta[0], delta[1]);
            }
        } else {
            owner.aim.reset();
        }

        if (owner.enabled && owner.mouse.connected()) owner.mouse.noteInput("Gyro", event.timestamp, System.nanoTime()-processingStarted);

        if (owner.lastReading - owner.lastStatus >= 1000) {
            owner.lastStatus = owner.lastReading;
            owner.publish(String.format(java.util.Locale.US,
                "%s | %d readings | %d moves\nX %.3f  Y %.3f  Z %.3f\n%s",
                AvailableGyroSensorSources.name(owner.active), owner.sensorReadings, owner.generatedMoves, x, y, z, owner.mouse.reportStatus()));
        }
    }
}
