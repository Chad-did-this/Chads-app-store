package com.chad.laptopreplacement.motion;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.os.SystemClock;

final class GyroSensorReadingProcessor {
    static void process(GyroMotionController owner,SensorEvent event) {
        if (!owner.running || owner.active == null || event.sensor != owner.active
                || event.sensor.getType() != Sensor.TYPE_GYROSCOPE
                || event.timestamp < owner.registrationTime || event.values.length < 3) return;

        long processingStarted = System.nanoTime();
        owner.lastReading = SystemClock.elapsedRealtime();
        owner.sensorReadings++;
        double x = event.values[0], y = event.values[1], z = event.values[2];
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
                "%s active | %d readings | %d moves\nX %.3f  Y %.3f  Z %.3f rad/s\n%s",
                "Gyroscope", owner.sensorReadings, owner.generatedMoves, x, y, z, owner.mouse.reportStatus()));
        }
    }
}
