package com.chad.laptopreplacement.motion;

import android.hardware.Sensor;
import android.os.SystemClock;

final class GyroSensorRegistrationAndWatchdog {
    static boolean registerNext(GyroMotionController owner) {
        if (owner.sensors == null) return false;
        while (owner.sourceIndex < AvailableGyroSensorSources.TYPES.length) {
            int type = AvailableGyroSensorSources.TYPES[owner.sourceIndex++];
            if (owner.requestedSource >= 0 && type != owner.requestedSource) continue;
            Sensor candidate = owner.sensors.getDefaultSensor(type);
            if (candidate == null) continue;
            owner.active = candidate;
            owner.registrationTime = SystemClock.elapsedRealtimeNanos();
            owner.sensorGeneration++;
            owner.lastReading = SystemClock.elapsedRealtime();
            owner.lastStatus = 0;
            owner.resetMotion();
            try {
                if (owner.sensors.registerListener(owner, candidate, 7000, 0, owner.worker.handler())) {
                    owner.publish(AvailableGyroSensorSources.name(owner.active) + ": waiting for readings");
                    return true;
                }
            } catch (RuntimeException ignored) {}
            owner.active = null;
        }
        owner.publish("No supported sensor delivering readings");
        return false;
    }



    static void checkSensors(GyroMotionController owner) {
            if (!owner.running) return;
            long now = SystemClock.elapsedRealtime();
            if (owner.active != null && now - owner.lastReading > 2500) {
                owner.publish(AvailableGyroSensorSources.name(owner.active) + ": no readings; trying another sensor");
                owner.unregister();
                owner.registerNext();
            } else if (owner.active == null) {
                owner.sourceIndex=0;
                owner.registerNext();
            }
            owner.handler.postDelayed(owner.watchdog, 500);
    }



    static void unregister(GyroMotionController owner) {
        owner.sensorGeneration++;
        if (owner.sensors != null) owner.sensors.unregisterListener(owner);
        owner.active = null;
        owner.resetMotion();
    }
}
