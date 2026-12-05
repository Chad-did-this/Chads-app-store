package com.chad.laptopreplacement.motion;

import android.hardware.Sensor;

final class AvailableGyroSensorSources {
    static final int[] TYPES = {
        Sensor.TYPE_GYROSCOPE,
        Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
        Sensor.TYPE_GAME_ROTATION_VECTOR,
        Sensor.TYPE_ROTATION_VECTOR,
        Sensor.TYPE_GRAVITY,
        Sensor.TYPE_ACCELEROMETER
    };




    static String name(Sensor active) {
        if (active == null) return "No sensor";
        switch (active.getType()) {
            case Sensor.TYPE_GYROSCOPE: return "Gyroscope";
            case Sensor.TYPE_GYROSCOPE_UNCALIBRATED: return "Raw gyroscope";
            case Sensor.TYPE_GAME_ROTATION_VECTOR: return "Game rotation sensor";
            case Sensor.TYPE_ROTATION_VECTOR: return "Rotation sensor";
            default: return "Tilt only (cannot sense all turns)";
        }
    }
}
