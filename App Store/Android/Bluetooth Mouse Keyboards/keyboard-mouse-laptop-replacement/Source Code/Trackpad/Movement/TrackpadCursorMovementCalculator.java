package com.chad.laptopreplacement.movement;

import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;

public final class TrackpadCursorMovementCalculator {
    private final BluetoothMouseAndKeyboardController bluetoothController;
    private final float density;
    private float sensitivity = 1.5f;
    private float remainingHorizontalMovement, remainingVerticalMovement;

    public TrackpadCursorMovementCalculator(BluetoothMouseAndKeyboardController bluetoothController, float density) {
        this.bluetoothController = bluetoothController;
        this.density = density;
    }


    public void sensitivity(float value) {
        sensitivity = value;
    }


    public void move(float deltaX, float deltaY) {
        remainingHorizontalMovement += deltaX * sensitivity / density;
        remainingVerticalMovement += deltaY * sensitivity / density;

        int dx = (int)remainingHorizontalMovement;
        int dy = (int)remainingVerticalMovement;
        remainingHorizontalMovement -= dx;
        remainingVerticalMovement -= dy;

        if (dx != 0 || dy != 0) bluetoothController.move(dx, dy);
    }


    public void reset() {
        remainingHorizontalMovement = remainingVerticalMovement = 0;
    }
}
