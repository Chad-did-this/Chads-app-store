package com.chad.bluetoothmouse.movement;

import com.chad.bluetoothmouse.connection.BluetoothMouse;

public final class CursorMovement {
    private final BluetoothMouse mouse;
    private final float density;
    private float sensitivity = 1.5f;
    private float carryX, carryY;

    public CursorMovement(BluetoothMouse mouse, float density) {
        this.mouse = mouse;
        this.density = density;
    }


    public void sensitivity(float value) {
        sensitivity = value;
    }


    public void move(float deltaX, float deltaY) {
        carryX += deltaX * sensitivity / density;
        carryY += deltaY * sensitivity / density;

        int dx = (int)carryX;
        int dy = (int)carryY;
        carryX -= dx;
        carryY -= dy;

        if (dx != 0 || dy != 0) mouse.move(dx, dy);
    }


    public void reset() {
        carryX = carryY = 0;
    }
}
