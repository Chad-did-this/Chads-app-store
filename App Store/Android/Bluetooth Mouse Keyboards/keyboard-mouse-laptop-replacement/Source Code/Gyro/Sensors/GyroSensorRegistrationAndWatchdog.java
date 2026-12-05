package com.chad.laptopreplacement.motion;

import android.hardware.Sensor;
import android.os.SystemClock;

final class GyroSensorRegistrationAndWatchdog {
    static boolean registerGyroscope(GyroMotionController owner) {
        owner.lastRegistrationAttempt = SystemClock.elapsedRealtime();

        if (owner.sensors == null) {
            owner.publish("Gyroscope unavailable: Android sensor service missing.");
            return false;
        }

        try {
            Sensor candidate = owner.sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);

            if (candidate == null) {
                owner.publish("Gyroscope unavailable: Android reports no gyroscope. No tilt fallback.");
                return false;
            }

            owner.active = candidate;
            owner.registrationTime = SystemClock.elapsedRealtimeNanos();
            owner.sensorGeneration++;
            owner.lastReading = SystemClock.elapsedRealtime();
            owner.lastStatus = 0;
            owner.resetMotion();

            if (owner.sensors.registerListener(owner,candidate,7000,0,owner.worker.handler())) {
                owner.publish("Gyroscope: waiting for readings from "+candidate.getName());
                return true;
            }
        } catch (RuntimeException failure) {
            owner.active = null;
        }

        owner.active = null;
        owner.publish("Gyroscope registration failed. Retrying gyroscope only.");
        return false;
    }





    static void checkSensors(GyroMotionController owner) {
        if (!owner.running) return;

        long now = SystemClock.elapsedRealtime();

        if (owner.active != null && GyroscopeRetryPolicy.readingsStalled(now,owner.lastReading)) {
            owner.unregister();
            owner.registerGyroscope();
        } else if (owner.active == null
                && GyroscopeRetryPolicy.retryDue(now,owner.lastRegistrationAttempt)) {
            owner.registerGyroscope();
        }

        owner.handler.postDelayed(owner.watchdog,500);
    }





    static void unregister(GyroMotionController owner) {
        owner.sensorGeneration++;
        if (owner.sensors != null) {
            try {
                owner.sensors.unregisterListener(owner);
            } catch (RuntimeException failure) {
                owner.publish("Gyroscope unregister failed.");
            }
        }

        owner.active = null;
        owner.resetMotion();
    }
}
